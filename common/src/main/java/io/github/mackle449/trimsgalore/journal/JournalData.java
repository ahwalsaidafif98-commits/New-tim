package io.github.mackle449.trimsgalore.journal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A player's saved dusts and saved designs, each list at most {@link #MAX_ENTRIES} (separate caps). Immutable; the
 * codecs enforce the caps and each entry's rules. A saved design always has a name (1-32 clean characters).
 *
 * <p>Disk form: {@code {"entries": [..], "designs": [..]}}; the first version stored the dust list bare, which still
 * loads (no designs). Wire form: the dust list, then the design list.
 */
public record JournalData(List<JournalEntry> entries, List<TrimDesign> designs) {
	public static final int MAX_ENTRIES = 32;
	public static final int MAX_DESIGNS = 32;
	public static final JournalData EMPTY = new JournalData(List.of(), List.of());

	public JournalData {
		entries = List.copyOf(entries);
		designs = List.copyOf(designs);
	}

	public JournalData(List<JournalEntry> entries) {
		this(entries, List.of());
	}

	private static final Codec<JournalData> STRICT = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
		JournalEntry.CODEC.listOf().fieldOf("entries").forGetter(JournalData::entries),
		TrimDesign.CODEC.listOf().fieldOf("designs").forGetter(JournalData::designs)
	).apply(i, JournalData::new));

	/**
	 * Strict when writing; lenient when reading: an entry or design that no longer validates (a style or palette that
	 * became invalid) is dropped and the rest are kept, with one log line per load. A list longer than its cap keeps
	 * the first 32. A bare list is the first version's dust-only form; a missing {@code designs} is empty.
	 */
	public static final Codec<JournalData> CODEC = Codec.of(STRICT, Codec.PASSTHROUGH.map(JournalData::lenient));

	private static JournalData lenient(Dynamic<?> stored) {
		var bare = stored.asStreamOpt();
		if (bare.result().isPresent()) {
			return new JournalData(lenientEntries(bare.result().get().toList()), List.of());
		}
		List<Dynamic<?>> entries = stored.get("entries").asStreamOpt().result().map(s -> s.<Dynamic<?>>map(d -> d).toList()).orElse(List.of());
		List<Dynamic<?>> designs = stored.get("designs").asStreamOpt().result().map(s -> s.<Dynamic<?>>map(d -> d).toList()).orElse(List.of());
		return new JournalData(lenientEntries(entries), lenientDesigns(designs));
	}

	private static List<JournalEntry> lenientEntries(List<? extends Dynamic<?>> stored) {
		List<JournalEntry> kept = new ArrayList<>();
		int dropped = 0;
		for (Dynamic<?> dynamic : stored) {
			var parsed = JournalEntry.CODEC.parse(dynamic);
			if (parsed.result().isPresent() && kept.size() < MAX_ENTRIES) {
				kept.add(parsed.result().get());
			} else {
				dropped++;
			}
		}
		if (dropped > 0) {
			TrimsGalore.LOGGER.warn("Dropped {} invalid or surplus journal entries while loading a player's journal", dropped);
		}
		return kept;
	}

	private static List<TrimDesign> lenientDesigns(List<? extends Dynamic<?>> stored) {
		List<TrimDesign> kept = new ArrayList<>();
		int dropped = 0;
		for (Dynamic<?> dynamic : stored) {
			var parsed = TrimDesign.CODEC.parse(dynamic);
			if (parsed.result().isPresent() && kept.size() < MAX_DESIGNS) {
				kept.add(named(parsed.result().get(), kept.size() + 1));
			} else {
				dropped++;
			}
		}
		if (dropped > 0) {
			TrimsGalore.LOGGER.warn("Dropped {} invalid or surplus saved designs while loading a player's journal", dropped);
		}
		return kept;
	}

	/** {@code design} with a clean name, "Design {@code number}" when it has none. */
	public static TrimDesign named(TrimDesign design, int number) {
		TrimDesign clean = design.withCleanName();
		return clean.name().isPresent() ? clean : new TrimDesign(java.util.Optional.of("Design " + number), clean.layer1(), clean.layer2());
	}

	public static final StreamCodec<ByteBuf, JournalData> STREAM_CODEC = StreamCodec.composite(
		JournalEntry.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_ENTRIES)), JournalData::entries,
		TrimDesign.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_DESIGNS)), JournalData::designs,
		JournalData::new);

	public int size() {
		return entries.size();
	}

	public boolean isFull() {
		return entries.size() >= MAX_ENTRIES;
	}

	public boolean hasLook(JournalEntry entry) {
		return entries.stream().anyMatch(e -> e.sameLook(entry));
	}

	/** This plus {@code entry} at the end (the caller checks fullness). */
	public JournalData with(JournalEntry entry) {
		List<JournalEntry> next = new ArrayList<>(entries);
		next.add(entry);
		return new JournalData(next, designs);
	}

	public JournalData without(int index) {
		List<JournalEntry> next = new ArrayList<>(entries);
		next.remove(index);
		return new JournalData(next, designs);
	}

	public JournalData renamed(int index, String name) {
		List<JournalEntry> next = new ArrayList<>(entries);
		next.set(index, next.get(index).named(name));
		return new JournalData(next, designs);
	}

	public boolean validIndex(int index) {
		return index >= 0 && index < entries.size();
	}

	// ---- saved designs ----------------------------------------------------------------------------------------

	public boolean designsFull() {
		return designs.size() >= MAX_DESIGNS;
	}

	/** Same drawing (name aside): what makes a design save a duplicate. */
	public boolean hasDesign(TrimDesign design) {
		return designs.stream().anyMatch(d -> d.layer1().equals(design.layer1()) && d.layer2().equals(design.layer2()));
	}

	/** This plus {@code design} at the end (the caller checks fullness and that it is named). */
	public JournalData withDesign(TrimDesign design) {
		List<TrimDesign> next = new ArrayList<>(designs);
		next.add(design);
		return new JournalData(entries, next);
	}

	public JournalData withoutDesign(int index) {
		List<TrimDesign> next = new ArrayList<>(designs);
		next.remove(index);
		return new JournalData(entries, next);
	}

	public JournalData designRenamed(int index, String name) {
		List<TrimDesign> next = new ArrayList<>(designs);
		TrimDesign d = next.get(index);
		next.set(index, new TrimDesign(java.util.Optional.of(name), d.layer1(), d.layer2()));
		return new JournalData(entries, next);
	}

	public boolean validDesignIndex(int index) {
		return index >= 0 && index < designs.size();
	}
}
