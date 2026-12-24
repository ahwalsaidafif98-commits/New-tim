package io.github.mackle449.trimsgalore.tuner;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.pricing.DustBill;
import io.github.mackle449.trimsgalore.pricing.DustDesign;
import io.github.mackle449.trimsgalore.pricing.DustPricing;
import io.github.mackle449.trimsgalore.pricing.DustTuning;
import io.github.mackle449.trimsgalore.pricing.PigmentTable;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimStyles;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TunedDust;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterial;

/**
 * The Dust Tuner's bill as item rows (pure; the server takes them from the ingredient slots, the screen lays the slots out by them): a {@link DustBill}
 * mapped to items, or the Modify bill. Order as the workbench's {@code tuBill}: base (stylish gem), materials (id
 * order), style additive, glow ink. A material row takes any item whose {@code provides_trim_material} is that
 * material (gold: gold ingots; coal: coal or charcoal); its icon and name are the first such item registered.
 */
public final class TunerBill {
	private TunerBill() {
	}

	/** What one row is. */
	public enum Kind {
		BASE, MATERIAL, ADDITIVE, GLOW
	}

	/**
	 * One row: {@code count} items matching {@code matches}; {@code material} set for a material row (the swatch
	 * hover marks the shades whose pick uses it).
	 */
	public record Row(Kind kind, Optional<Identifier> material, int count, ItemStack icon, Predicate<ItemStack> matches) {
	}

	/** The rows of a craft of {@code bill} (count already in it). */
	public static List<Row> craft(DustBill bill, DustTuning tuning, Optional<Holder<TrimStyle>> style) {
		List<Row> rows = new ArrayList<>();
		if (bill.base() > 0) {
			Item item = costItem(tuning.baseItem(), DustTuning.DEFAULT.baseItem());
			rows.add(new Row(Kind.BASE, Optional.empty(), bill.base(), new ItemStack(item), s -> s.is(item)));
		}
		bill.materials().forEach((material, count) -> rows.add(material(material, count)));
		style.ifPresent(s -> {
			if (bill.additive() > 0) {
				rows.add(additive(s, bill.additive()));
			}
		});
		if (bill.glowInk() > 0) {
			Item item = costItem(tuning.glowItem(), DustTuning.DEFAULT.glowItem());
			rows.add(new Row(Kind.GLOW, Optional.empty(), bill.glowInk(), new ItemStack(item), s -> s.is(item)));
		}
		return rows;
	}

	/**
	 * The Modify bill (workbench {@code tuModBill}): for each of the {@code dust} stack's items, 1 of every material
	 * the new design's price uses that the dust lacked ({@link #dustMaterials}), the style's additive if the style is
	 * new, a glow ink sac if glow is new. No base cost.
	 */
	public static List<Row> modify(ItemStack dust, DustBill newBill, TunerSettings settings, PigmentTable table, DustTuning tuning) {
		int n = dust.getCount();
		Set<Identifier> had = dustMaterials(dust, table, tuning);
		List<Row> rows = new ArrayList<>();
		boolean special = TunedDust.isSpecial(dust); // stays special: its palette is the preset, no materials
		for (Identifier material : special ? Set.<Identifier>of() : newBill.materials().keySet()) {
			if (!had.contains(material)) {
				rows.add(material(material, tuning.materialItems(n)));
			}
		}
		TrimStyleComponent old = dust.get(TrimsGaloreComponents.STYLE.get());
		Optional<Holder<TrimStyle>> oldStyle = old == null ? Optional.empty() : old.style();
		settings.style().ifPresent(s -> {
			boolean same = oldStyle.isPresent() && TrimStyles.same(oldStyle.get(), s);
			if (!same && tuning.additiveItems(n) > 0) {
				rows.add(additive(s, tuning.additiveItems(n)));
			}
		});
		if (settings.glow() && (old == null || !old.glow()) && tuning.glowCount() > 0) {
			Item item = costItem(tuning.glowItem(), DustTuning.DEFAULT.glowItem());
			rows.add(new Row(Kind.GLOW, Optional.empty(), tuning.glowCount() * n, new ItemStack(item), s -> s.is(item)));
		}
		return rows;
	}

	/**
	 * The materials a dust already holds, which Modify does not charge again: a mortar dust's composition, a tuned
	 * dust's own price picks (its palette priced as a design), none for special dust (the server has no preset palette).
	 */
	public static Set<Identifier> dustMaterials(ItemStack dust, PigmentTable table, DustTuning tuning) {
		Set<Identifier> out = new TreeSet<>();
		DustComposition composition = dust.get(TrimsGaloreComponents.DUST.get());
		if (composition != null) {
			composition.weights().keySet().forEach(k -> out.add(k.identifier()));
		}
		TunedDust tuned = dust.get(TrimsGaloreComponents.TUNED.get());
		if (tuned != null && tuned.palette().isPresent() && !table.isEmpty()) {
			out.addAll(DustPricing.price(new DustDesign(tuned.palette().get(), Optional.empty(), false), 1, table, tuning).materials().keySet());
		}
		return out;
	}

	/** An additive whose ingredient lists no item can't be paid (never free): its row shows a barrier and stays missing. */
	private static Row additive(Holder<TrimStyle> style, int count) {
		ItemStack icon = style.value().additive().items().findFirst().map(h -> new ItemStack(h.value())).orElse(new ItemStack(Items.BARRIER));
		return new Row(Kind.ADDITIVE, Optional.empty(), count, icon, s -> style.value().additive().test(s));
	}

	private static Row material(Identifier material, int count) {
		Item item = materialItem(material).orElse(Items.BARRIER);
		return new Row(Kind.MATERIAL, Optional.of(material), count, new ItemStack(item), s -> providesMaterial(s, material));
	}

	/** True if {@code stack} provides trim material {@code material} (its {@code provides_trim_material}). */
	public static boolean providesMaterial(ItemStack stack, Identifier material) {
		Holder<TrimMaterial> holder = stack.get(DataComponents.PROVIDES_TRIM_MATERIAL);
		return holder != null && holder.unwrapKey().map(ResourceKey::identifier).filter(material::equals).isPresent();
	}

	private static final Map<Identifier, Optional<Item>> MATERIAL_ITEMS = new LinkedHashMap<>();

	/** The first registered item providing {@code material} by default (its row's icon and name). */
	public static synchronized Optional<Item> materialItem(Identifier material) {
		return MATERIAL_ITEMS.computeIfAbsent(material, m -> BuiltInRegistries.ITEM.stream()
			.filter(item -> providesMaterial(item.getDefaultInstance(), m)).findFirst());
	}

	private static final Set<Identifier> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/**
	 * The item {@code id} names; an id that doesn't resolve (a pack typo, a removed mod) must not make the cost free:
	 * warns once and uses the built-in {@code fallback} instead.
	 */
	static Item costItem(Identifier id, Identifier fallback) {
		Optional<Item> item = BuiltInRegistries.ITEM.getOptional(id).filter(i -> i != Items.AIR);
		if (item.isPresent()) {
			return item.get();
		}
		if (WARNED.add(id)) {
			TrimsGalore.LOGGER.warn("dust_tuning names unknown item {}; charging {} instead", id, fallback);
		}
		return BuiltInRegistries.ITEM.getValue(fallback);
	}

	/** Most points one shade's price mixes (scheme C: 1-2 points; {@link DustPricing}). */
	private static final int PRICE_POINTS_PER_SHADE = 2;

	/**
	 * The most rows a craft bill can have: base, one material per price point of every shade, additive, glow ink. The
	 * tuner has this many ingredient slots.
	 */
	public static final int MAX_ROWS = 3 + TrimPalette.SIZE * PRICE_POINTS_PER_SHADE;

	/**
	 * What an ingredient slot laid out for {@code item} (a row's icon) accepts, as its row does: any item providing the
	 * same trim material, anything the style's additive takes, else that item. {@code key} identifies the row kind, so a
	 * layout can't list one twice.
	 */
	public record Accepts(String key, Predicate<ItemStack> matches) {
	}

	/** The slot rule for a row whose icon is {@code item}; empty for air. */
	public static Optional<Accepts> accepts(Item item, HolderLookup.Provider registries) {
		if (item == Items.AIR) {
			return Optional.empty();
		}
		ItemStack stack = item.getDefaultInstance();
		Holder<TrimMaterial> material = stack.get(DataComponents.PROVIDES_TRIM_MATERIAL);
		Optional<Identifier> materialId = material == null ? Optional.empty() : material.unwrapKey().map(ResourceKey::identifier);
		if (materialId.isPresent()) {
			Identifier id = materialId.get();
			return Optional.of(new Accepts("material:" + id, s -> providesMaterial(s, id)));
		}
		Optional<Holder<TrimStyle>> style = TrimStyles.byAdditive(registries, stack);
		if (style.isPresent()) {
			Holder<TrimStyle> s0 = style.get();
			return Optional.of(new Accepts("additive:" + s0.unwrapKey().map(k -> k.identifier().toString()).orElse(item.toString()),
				s -> s0.value().additive().test(s)));
		}
		return Optional.of(new Accepts("item:" + BuiltInRegistries.ITEM.getKey(item), s -> s.is(item)));
	}

	/** How many items of {@code row} {@code container} holds (any slot). */
	public static int have(Container container, Row row) {
		int n = 0;
		for (int i = 0; i < container.getContainerSize(); i++) {
			ItemStack s = container.getItem(i);
			if (!s.isEmpty() && row.matches().test(s)) {
				n += s.getCount();
			}
		}
		return n;
	}

	/** True if {@code container} holds every row. */
	public static boolean covered(Container container, List<Row> rows) {
		for (Row row : rows) {
			if (have(container, row) < row.count()) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Server: takes exactly {@code rows} from {@code container} (slot order) if every row is there; false and nothing
	 * taken otherwise. Rows never share items (an additive is never a trim material). Extras stay.
	 */
	public static boolean consume(Container container, List<Row> rows) {
		if (!covered(container, rows)) {
			return false;
		}
		for (Row row : rows) {
			int left = row.count();
			for (int i = 0; i < container.getContainerSize() && left > 0; i++) {
				ItemStack s = container.getItem(i);
				if (!s.isEmpty() && row.matches().test(s)) {
					int take = Math.min(left, s.getCount());
					container.removeItem(i, take);
					left -= take;
				}
			}
		}
		container.setChanged();
		return true;
	}
}
