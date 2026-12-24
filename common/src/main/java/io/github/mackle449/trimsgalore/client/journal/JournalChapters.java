package io.github.mackle449.trimsgalore.client.journal;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevels;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/**
 * The journal's guide: chapters (each unlocked at a knowledge level read from the synced {@link KnowledgeLevels}, never
 * hardcoded) and their recipe pages. The recipe grids mirror the recipe JSONs under {@code data/trimsgalore/recipe}; mortar pages mirror {@code MortarRules}.
 */
final class JournalChapters {
	enum Kind {
		CRAFT("screen.trimsgalore.journal.crafting"),
		SMITH("screen.trimsgalore.journal.smithing"),
		GRIND("screen.trimsgalore.journal.grindstone"),
		/** The mortar block: up to 8 items in the bowl (grid positions), ground into the output. */
		MORTAR("screen.trimsgalore.journal.mortar_bowl");

		final String key;

		Kind(String key) {
			this.key = key;
		}
	}

	/** One slot: alternatives cycled over time (a tag, or "any template"); empty = an empty slot. */
	record Slot(List<ItemStack> options) {
		static final Slot EMPTY = new Slot(List.of());

		static Slot of(ItemStack stack) {
			return new Slot(List.of(stack));
		}

		ItemStack at(long seconds) {
			return options.isEmpty() ? ItemStack.EMPTY : options.get((int) (seconds % options.size()));
		}
	}

	/**
	 * A recipe page: a 3x3 grid for crafting (nine slots), three slots for smithing, or what goes into the mortar. {@code outputCycle}, when not
	 * empty, replaces {@code output} with alternatives cycled in step with the input slots (one recipe page for many recipes).
	 */
	record Recipe(Component title, Kind kind, List<Slot> inputs, ItemStack output, int level, Optional<Component> note, ItemStack extra,
			List<ItemStack> outputCycle) {
		Recipe(Component title, Kind kind, List<Slot> inputs, ItemStack output, int level, Optional<Component> note) {
			this(title, kind, inputs, output, level, note, ItemStack.EMPTY, List.of());
		}

		Recipe(Component title, Kind kind, List<Slot> inputs, ItemStack output, int level, Optional<Component> note, ItemStack extra) {
			this(title, kind, inputs, output, level, note, extra, List.of());
		}

		/** A mortar recipe of dust + additive (drawn with a "+"), not of raw parts. */
		boolean plus() {
			return kind == Kind.MORTAR && inputs.getFirst().options().stream().anyMatch(s -> s.is(TrimsGaloreItems.TRIMMING_DUST.get()));
		}

		Slot outputSlot() {
			return outputCycle.isEmpty() ? Slot.of(output) : new Slot(outputCycle);
		}
	}

	/**
	 * Armor trim template -> the block its shard copy recipe takes ({@code data/trimsgalore/recipe/<name>_template_shard_copy.json};
	 * pinned against those files by {@code JournalChaptersTest}). The first alternative where the recipe takes several.
	 */
	static final Map<String, String> SHARD_COPY_BLOCKS = shardCopyBlocks();

	private static Map<String, String> shardCopyBlocks() {
		Map<String, String> m = new LinkedHashMap<>();
		m.put("sentry", "cobblestone");
		m.put("dune", "sandstone");
		m.put("coast", "cobblestone");
		m.put("wild", "mossy_cobblestone");
		m.put("ward", "cobbled_deepslate");
		m.put("eye", "end_stone");
		m.put("vex", "cobblestone");
		m.put("tide", "prismarine");
		m.put("snout", "blackstone");
		m.put("rib", "netherrack");
		m.put("spire", "purpur_block");
		m.put("silence", "cobbled_deepslate");
		m.put("raiser", "terracotta");
		m.put("host", "terracotta");
		m.put("shaper", "terracotta");
		m.put("wayfinder", "terracotta");
		m.put("flow", "breeze_rod");
		m.put("bolt", "copper_block");
		return java.util.Collections.unmodifiableMap(m);
	}

	private static final String PREFIX = "screen.trimsgalore.journal.recipe.";

	private JournalChapters() {
	}

	static Identifier style(String path) {
		return TrimsGalore.id(path);
	}

	/** Every recipe page the book can show, by name (real recipe ids where one exists); built for the current registries and levels. */
	static Map<String, Recipe> recipes(HolderLookup.Provider registries, KnowledgeLevels levels) {
		return new Maker(registries, levels).all();
	}

	/** A dust (parts = materials with counts, blended like the mortar) with an optional style and glow; palette-only pictures have no item. */
	static ItemStack dust(HolderLookup.Provider registries, Map<String, Integer> parts, String style, boolean glow) {
		List<DustComposition> inputs = new ArrayList<>();
		parts.forEach((name, count) -> {
			for (int i = 0; i < count; i++) {
				inputs.add(DustComposition.of(ResourceKey.create(Registries.TRIM_MATERIAL, Identifier.parse(name.contains(":") ? name : "minecraft:" + name))));
			}
		});
		return new Maker(registries, KnowledgeLevels.EMPTY).dust(DustComposition.blend(inputs), style, glow);
	}

	/** A sample armor piece trimmed with the dust of {@code parts}, or with the 8-color {@code palette}. */
	static ItemStack armor(HolderLookup.Provider registries, Map<String, Integer> parts, List<Integer> palette, String style, boolean glow) {
		Maker m = new Maker(registries, KnowledgeLevels.EMPTY);
		if (palette.isEmpty()) {
			return m.armor(dust(registries, parts, style, glow));
		}
		ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
		registries.lookupOrThrow(Registries.TRIM_PATTERN).get(TrimPatterns.COAST).ifPresent(pattern -> {
			Optional<Holder<TrimStyle>> holder = style == null ? Optional.empty() : styleHolder(registries, style(style));
			armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(new PatternSource.Vanilla(pattern),
				new PaletteSource.Colors(TrimPalette.of(palette.stream().mapToInt(Integer::intValue).toArray())), holder, glow));
		});
		return armor;
	}

	private record Maker(HolderLookup.Provider registries, KnowledgeLevels levels) {
		Map<String, Recipe> all() {
			Map<String, Recipe> out = new LinkedHashMap<>();
			out.put("trimsgalore:mortar_and_pestle", mortar());
			out.put("trimsgalore:mortar/blend", blend());
			out.put("trimsgalore:trimming_journal", journal());
			out.put("trimsgalore:dust_trim", dustTrim());
			out.put("trimsgalore:mortar/glow", glow());
			out.put("trimsgalore:trim_shards", grind());
			out.put("trimsgalore:stylish_gem", gem());
			out.put("trimsgalore:mortar/style/slime", styled("slime", TrimMaterials.EMERALD));
			out.put("trimsgalore:mortar/style/pulsing", styled("pulsing", TrimMaterials.GOLD));
			out.put("trimsgalore:mortar/style/twinkling", styled("twinkling", TrimMaterials.LAPIS));
			out.put("trimsgalore:mortar/style/magmatic", styled("magmatic", TrimMaterials.REDSTONE));
			out.put("trimsgalore:mortar/style/echoing", styled("echoing", TrimMaterials.AMETHYST));
			out.put("trimsgalore:mortar/style/gateway", styled("gateway", TrimMaterials.DIAMOND));
			out.put("trimsgalore:mortar/style/voided", styled("voided", TrimMaterials.DIAMOND));
			out.put("trimsgalore:trimming_station", station());
			out.put("trimsgalore:blank_trim_template", blank());
			out.put("trimsgalore:copy_trim_template", copy());
			out.put("trimsgalore:template_shard_copy", shardCopy());
			out.put("trimsgalore:design_trim", designTrim());
			out.put("trimsgalore:dust_tuner", tuner());
			return out;
		}

		// ---- stacks ---------------------------------------------------------------------------------------

		ItemStack dust(ResourceKey<TrimMaterial> material, String style, boolean glow) {
			return dust(DustComposition.of(material), style, glow);
		}

		ItemStack dust(DustComposition composition, String style, boolean glow) {
			ItemStack stack = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
			stack.set(TrimsGaloreComponents.DUST.get(), composition);
			Optional<Holder<TrimStyle>> holder = style == null ? Optional.empty() : styleHolder(registries, style(style));
			if (holder.isPresent() || glow) {
				stack.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(holder, glow));
			}
			return stack;
		}

		ItemStack armor(ItemStack dust) {
			ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
			Optional<Holder.Reference<TrimPattern>> pattern = registries.lookupOrThrow(Registries.TRIM_PATTERN).get(TrimPatterns.COAST);
			DustComposition composition = dust.get(TrimsGaloreComponents.DUST.get());
			if (pattern.isPresent() && composition != null) {
				TrimStyleComponent style = dust.get(TrimsGaloreComponents.STYLE.get());
				armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(new PatternSource.Vanilla(pattern.get()), new PaletteSource.Blend(composition),
					style == null ? Optional.empty() : style.style(), style != null && style.glow()));
			}
			return armor;
		}

		Slot tag(String namespacePath, Item... fallback) {
			List<ItemStack> options = new ArrayList<>();
			Identifier id = Identifier.parse(namespacePath);
			BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, id)).forEach(h -> options.add(new ItemStack(h)));
			if (options.isEmpty()) {
				for (Item item : fallback) {
					options.add(new ItemStack(item));
				}
			}
			return new Slot(options);
		}

		Slot template() {
			Slot slot = tag(TrimsGalore.MOD_ID + ":trim_templates", Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE);
			return slot;
		}

		/** Any {@code #trimsgalore:any_trim_templates} template. */
		Slot anyTemplate() {
			return tag(TrimsGalore.MOD_ID + ":any_trim_templates", Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE);
		}

		Slot item(Item item) {
			return Slot.of(new ItemStack(item));
		}

		Slot item(ItemStack stack) {
			return Slot.of(stack);
		}

		Component title(String key) {
			return Component.translatable(PREFIX + key);
		}

		Optional<Component> note(String key) {
			return Optional.of(Component.translatable(PREFIX + key));
		}

		// ---- recipes --------------------------------------------------------------------------------------

		private List<Slot> grid(Slot... slots) {
			List<Slot> out = new ArrayList<>(List.of(slots));
			while (out.size() < 9) {
				out.add(Slot.EMPTY);
			}
			return out;
		}

		Recipe mortar() {
			Slot k = item(Items.DEEPSLATE); // the recipe takes any #trimsgalore:mortar_stone; the page shows one, for a clean picture
			return new Recipe(title("mortar"), Kind.CRAFT, grid(Slot.EMPTY, item(Items.FLINT), Slot.EMPTY, k, item(Items.BOWL), k, k, k, k),
				new ItemStack(TrimsGaloreItems.MORTAR_AND_PESTLE.get()), 0, Optional.empty());
		}

		Recipe blend() {
			Map<ResourceKey<TrimMaterial>, Integer> weights = new LinkedHashMap<>();
			weights.put(TrimMaterials.DIAMOND, DustComposition.TOTAL / 3);
			weights.put(TrimMaterials.AMETHYST, DustComposition.TOTAL - DustComposition.TOTAL / 3);
			ItemStack out = dust(DustComposition.create(weights).getOrThrow(), null, false).copyWithCount(3);
			return new Recipe(title("dust"), Kind.MORTAR, List.of(item(Items.DIAMOND), item(new ItemStack(Items.AMETHYST_SHARD, 2))),
				out, 0, note("dust.note"));
		}

		Recipe journal() {
			return new Recipe(title("journal"), Kind.CRAFT, grid(item(Items.BOOK), template()),
				new ItemStack(TrimsGaloreItems.TRIMMING_JOURNAL.get()), 0, Optional.empty());
		}

		Recipe dustTrim() {
			ItemStack dust = dust(TrimMaterials.GOLD, null, false);
			return new Recipe(title("dust_trim"), Kind.SMITH, List.of(template(), item(Items.IRON_CHESTPLATE), item(dust)), armor(dust), 0, Optional.empty());
		}

		Recipe glow() {
			return new Recipe(title("glow"), Kind.MORTAR, List.of(item(dust(TrimMaterials.EMERALD, null, false)), item(Items.GLOW_INK_SAC)),
				dust(TrimMaterials.EMERALD, null, true), levels.glowLevel(), Optional.empty());
		}

		Recipe styled(String style, ResourceKey<TrimMaterial> material) {
			Slot additive = styleHolder(registries, style(style))
				.map(h -> new Slot(h.value().additive().items().map(ItemStack::new).toList())).orElse(Slot.EMPTY);
			Component name = styleHolder(registries, style(style)).map(h -> h.value().description()).orElse(Component.literal(style));
			return new Recipe(Component.translatable(PREFIX + "style", name), Kind.MORTAR,
				List.of(item(dust(material, null, false)), additive),
				dust(material, style, false), levels.styleLevel(), note("style.note"));
		}

		/** The grindstone: a trimmed piece in, the bare piece and a trim shard out. */
		Recipe grind() {
			ItemStack dust = dust(TrimMaterials.GOLD, null, false);
			return new Recipe(title("shards"), Kind.GRIND, List.of(item(armor(dust))), new ItemStack(Items.IRON_CHESTPLATE), 0,
				note("shards.note"), new ItemStack(TrimsGaloreItems.TRIM_SHARDS.get()));
		}

		Recipe gem() {
			Slot s = item(TrimsGaloreItems.TRIM_SHARDS.get());
			Slot d = item(Items.DIAMOND);
			return new Recipe(title("gem"), Kind.CRAFT, grid(Slot.EMPTY, d, Slot.EMPTY, s, Slot.EMPTY, s, Slot.EMPTY, d),
				new ItemStack(TrimsGaloreItems.STYLISH_GEM.get()), 0, Optional.empty());
		}

		/** Four stylish gems around a smithing table with a comparator below; the block is unreleased, so its slot may be empty. */
		Recipe tuner() {
			Slot g = item(TrimsGaloreItems.STYLISH_GEM.get());
			ItemStack out = new ItemStack(BuiltInRegistries.ITEM.getValue(TrimsGalore.id("dust_tuner")));
			return new Recipe(title("tuner"), Kind.CRAFT, grid(g, Slot.EMPTY, g, Slot.EMPTY, item(Items.SMITHING_TABLE), Slot.EMPTY, g, item(Items.COMPARATOR), g),
				out, 0, Optional.empty());
		}

		Recipe station() {
			Slot s = item(TrimsGaloreItems.TRIM_SHARDS.get());
			Slot t = anyTemplate();
			return new Recipe(title("station"), Kind.CRAFT, grid(s, t, s, t, item(Items.SMITHING_TABLE), t, s, t, s),
				new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(TrimsGalore.id("trimming_station"))),
				0, Optional.empty());
		}

		Recipe blank() {
			Slot c = item(io.github.mackle449.trimsgalore.config.TrimsGaloreConfig.displayedItem());
			return new Recipe(title("blank"), Kind.CRAFT, grid(Slot.EMPTY, c, Slot.EMPTY, c, template(), c, Slot.EMPTY, c, Slot.EMPTY),
				new ItemStack(TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get()), 0, Optional.empty());
		}

		Recipe copy() {
			Slot d = item(Items.DIAMOND);
			Slot t = new Slot(List.of(new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()), new ItemStack(TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get())));
			return new Recipe(title("copy"), Kind.CRAFT, grid(d, t, d, d, item(io.github.mackle449.trimsgalore.config.TrimsGaloreConfig.displayedItem()),
				d, d, d, d), new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get(), 2), 0, note("copy.note"));
		}

		/** Every shard copy recipe on one page: the template, its block and the shards, cycling in step. */
		Recipe shardCopy() {
			List<ItemStack> templates = new ArrayList<>();
			List<ItemStack> blocks = new ArrayList<>();
			for (Map.Entry<String, String> e : SHARD_COPY_BLOCKS.entrySet()) {
				Item template = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(e.getKey() + "_armor_trim_smithing_template"));
				Item block = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(e.getValue()));
				if (template != Items.AIR && block != Items.AIR) {
					templates.add(new ItemStack(template));
					blocks.add(new ItemStack(block));
				}
			}
			if (templates.isEmpty()) {
				templates.add(new ItemStack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE));
				blocks.add(new ItemStack(Items.COBBLESTONE));
			}
			Slot shard = item(TrimsGaloreItems.TRIM_SHARDS.get());
			// The recipe's layout: " T " / " B " / "S S".
			return new Recipe(title("shard_copy"), Kind.CRAFT,
				grid(Slot.EMPTY, new Slot(templates), Slot.EMPTY, Slot.EMPTY, new Slot(blocks), Slot.EMPTY, shard, Slot.EMPTY, shard),
				templates.getFirst().copyWithCount(2), 0, note("shard_copy.note"), ItemStack.EMPTY,
				templates.stream().map(t -> t.copyWithCount(2)).toList());
		}

		Recipe designTrim() {
			ItemStack dust = dust(TrimMaterials.GOLD, null, false);
			return new Recipe(title("design_trim"), Kind.SMITH, List.of(item(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()), item(Items.IRON_CHESTPLATE), item(dust)),
				armor(dust), 0, note("design_trim.note"));
		}
	}

	/** The style with registry id {@code id} from the given registries (the client's, so packs' styles work too). */
	static Optional<Holder<TrimStyle>> styleHolder(HolderLookup.Provider registries, Identifier id) {
		return registries.lookupOrThrow(TrimStyle.KEY).get(ResourceKey.create(TrimStyle.KEY, id)).map(h -> (Holder<TrimStyle>) h);
	}
}
