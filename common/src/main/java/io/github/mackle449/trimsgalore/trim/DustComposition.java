package io.github.mackle449.trimsgalore.trim;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;
import net.minecraft.world.item.equipment.trim.TrimMaterial;

/**
 * What a trimming dust is made of: trim material keys with whole-number weights summing to {@link #TOTAL}.
 * Keyed by {@link ResourceKey} (not Holder) so the codecs stay registry-free; the client resolves colors later.
 * Compares by value so equal compositions stack.
 */
public final class DustComposition implements TooltipProvider {
	/** LCM of 1..8, so blends of 1-8 equal parts are exact. */
	public static final int TOTAL = 840;
	public static final int MAX_MATERIALS = 16;

	private record Entry(Identifier material, int weight) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
			Identifier.CODEC.fieldOf("material").forGetter(Entry::material),
			Codec.INT.fieldOf("weight").forGetter(Entry::weight)
		).apply(i, Entry::new));
	}

	private static final Comparator<ResourceKey<TrimMaterial>> KEY_ORDER = Comparator.comparing(ResourceKey::identifier);

	/** {@code [{"material":"minecraft:gold","weight":840}]}; rejects bad counts, weights, duplicates and sums. */
	public static final Codec<DustComposition> CODEC =
		Entry.CODEC.listOf().comapFlatMap(DustComposition::fromEntries, DustComposition::entries);

	public static final StreamCodec<ByteBuf, DustComposition> STREAM_CODEC = StreamCodec.of(
		(buf, c) -> {
			ByteBufCodecs.VAR_INT.encode(buf, c.weights.size());
			for (Map.Entry<ResourceKey<TrimMaterial>, Integer> e : c.weights.entrySet()) {
				Identifier.STREAM_CODEC.encode(buf, e.getKey().identifier());
				ByteBufCodecs.VAR_INT.encode(buf, e.getValue());
			}
		},
		buf -> {
			int size = ByteBufCodecs.VAR_INT.decode(buf);
			if (size < 1 || size > MAX_MATERIALS) {
				throw new DecoderException("Dust composition needs 1-" + MAX_MATERIALS + " materials, got " + size);
			}
			List<Entry> entries = new ArrayList<>(size);
			for (int i = 0; i < size; i++) {
				entries.add(new Entry(Identifier.STREAM_CODEC.decode(buf), ByteBufCodecs.VAR_INT.decode(buf)));
			}
			return fromEntries(entries).getOrThrow(DecoderException::new);
		});

	private final SortedMap<ResourceKey<TrimMaterial>, Integer> weights;

	private DustComposition(SortedMap<ResourceKey<TrimMaterial>, Integer> weights) {
		this.weights = Collections.unmodifiableSortedMap(weights);
	}

	/** Validates and builds; the only ways to make a composition are this, {@link #of} and {@link #blend}. */
	public static DataResult<DustComposition> create(Map<ResourceKey<TrimMaterial>, Integer> weights) {
		if (weights.isEmpty() || weights.size() > MAX_MATERIALS) {
			return DataResult.error(() -> "Dust composition needs 1-" + MAX_MATERIALS + " materials, got " + weights.size());
		}
		long sum = 0;
		for (int w : weights.values()) {
			if (w <= 0) {
				return DataResult.error(() -> "Dust weights must be positive, got " + w);
			}
			sum += w;
		}
		if (sum != TOTAL) {
			long s = sum;
			return DataResult.error(() -> "Dust weights must sum to " + TOTAL + ", got " + s);
		}
		TreeMap<ResourceKey<TrimMaterial>, Integer> sorted = new TreeMap<>(KEY_ORDER);
		sorted.putAll(weights);
		return DataResult.success(new DustComposition(sorted));
	}

	private static DataResult<DustComposition> fromEntries(List<Entry> entries) {
		Map<ResourceKey<TrimMaterial>, Integer> map = new TreeMap<>(KEY_ORDER);
		for (Entry e : entries) {
			if (map.put(ResourceKey.create(Registries.TRIM_MATERIAL, e.material()), e.weight()) != null) {
				return DataResult.error(() -> "Duplicate dust material " + e.material());
			}
		}
		return create(map);
	}

	private List<Entry> entries() {
		return weights.entrySet().stream().map(e -> new Entry(e.getKey().identifier(), e.getValue())).toList();
	}

	/** A single material at full weight. */
	public static DustComposition of(ResourceKey<TrimMaterial> material) {
		TreeMap<ResourceKey<TrimMaterial>, Integer> map = new TreeMap<>(KEY_ORDER);
		map.put(material, TOTAL);
		return new DustComposition(map);
	}

	/**
	 * Mixes inputs, each counting as one equal part. Rounds to {@link #TOTAL} by largest remainder (ties by key
	 * order), drops zeros, and past {@link #MAX_MATERIALS} drops the smallest weights (ties: later key first) and
	 * renormalizes.
	 */
	public static DustComposition blend(List<DustComposition> inputs) {
		if (inputs.isEmpty()) {
			throw new IllegalArgumentException("Cannot blend zero inputs");
		}
		// Each input contributes weight/TOTAL of one part, so a key's raw share is sum(weights) out of TOTAL * n.
		Map<ResourceKey<TrimMaterial>, Long> raw = new TreeMap<>(KEY_ORDER);
		for (DustComposition in : inputs) {
			in.weights.forEach((k, w) -> raw.merge(k, (long) w, Long::sum));
		}
		Map<ResourceKey<TrimMaterial>, Integer> rounded = apportion(raw, (long) TOTAL * inputs.size());
		rounded.values().removeIf(w -> w == 0);
		if (rounded.size() > MAX_MATERIALS) {
			List<Map.Entry<ResourceKey<TrimMaterial>, Integer>> byWeight = new ArrayList<>(rounded.entrySet());
			byWeight.sort(LARGEST_FIRST);
			Map<ResourceKey<TrimMaterial>, Long> kept = new TreeMap<>(KEY_ORDER);
			long keptSum = 0;
			for (Map.Entry<ResourceKey<TrimMaterial>, Integer> e : byWeight.subList(0, MAX_MATERIALS)) {
				kept.put(e.getKey(), (long) e.getValue());
				keptSum += e.getValue();
			}
			rounded = apportion(kept, keptSum);
		}
		return create(rounded).getOrThrow();
	}

	/** Largest weight first; earlier key first among ties. */
	private static final Comparator<Map.Entry<ResourceKey<TrimMaterial>, Integer>> LARGEST_FIRST =
		Map.Entry.<ResourceKey<TrimMaterial>, Integer>comparingByValue().reversed()
			.thenComparing(Map.Entry.comparingByKey(KEY_ORDER));

	/** Scales raw shares (out of {@code rawTotal}) to {@link #TOTAL} by largest remainder; ties by key order. */
	private static Map<ResourceKey<TrimMaterial>, Integer> apportion(Map<ResourceKey<TrimMaterial>, Long> raw, long rawTotal) {
		Map<ResourceKey<TrimMaterial>, Integer> result = new TreeMap<>(KEY_ORDER);
		Map<ResourceKey<TrimMaterial>, Long> remainders = new TreeMap<>(KEY_ORDER);
		int assigned = 0;
		for (Map.Entry<ResourceKey<TrimMaterial>, Long> e : raw.entrySet()) {
			long scaled = e.getValue() * TOTAL;
			int floor = (int) (scaled / rawTotal);
			result.put(e.getKey(), floor);
			remainders.put(e.getKey(), scaled % rawTotal);
			assigned += floor;
		}
		List<ResourceKey<TrimMaterial>> order = new ArrayList<>(remainders.keySet()); // key order
		// List.sort is stable, so equal remainders keep key order.
		order.sort(Comparator.comparing((ResourceKey<TrimMaterial> k) -> remainders.get(k)).reversed());
		for (int i = 0; i < TOTAL - assigned; i++) {
			result.merge(order.get(i), 1, Integer::sum);
		}
		return result;
	}

	public SortedMap<ResourceKey<TrimMaterial>, Integer> weights() {
		return weights;
	}

	public int weight(ResourceKey<TrimMaterial> material) {
		return weights.getOrDefault(material, 0);
	}

	/** Lists materials by description with percentages, largest first; keys missing from the registry are skipped. */
	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> consumer, TooltipFlag flag, DataComponentGetter components) {
		Optional<? extends HolderLookup.RegistryLookup<TrimMaterial>> registry = context.registries().lookup(Registries.TRIM_MATERIAL);
		if (registry.isEmpty()) {
			return;
		}
		List<Map.Entry<ResourceKey<TrimMaterial>, Integer>> sorted = new ArrayList<>(weights.entrySet());
		sorted.sort(LARGEST_FIRST);
		for (Map.Entry<ResourceKey<TrimMaterial>, Integer> e : sorted) {
			registry.get().get(e.getKey()).ifPresent(material -> consumer.accept(
				Component.literal(percent(e.getValue()) + " ").append(material.value().description())));
		}
	}

	static String percent(int weight) {
		String s = String.format(Locale.ROOT, "%.1f", weight * 100.0 / TOTAL);
		return (s.endsWith(".0") ? s.substring(0, s.length() - 2) : s) + "%";
	}

	@Override
	public boolean equals(Object o) {
		return this == o || o instanceof DustComposition other && weights.equals(other.weights);
	}

	@Override
	public int hashCode() {
		return weights.hashCode();
	}

	@Override
	public String toString() {
		return "DustComposition" + weights;
	}
}
