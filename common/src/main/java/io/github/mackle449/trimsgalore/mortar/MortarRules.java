package io.github.mackle449.trimsgalore.mortar;

import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevels;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimStyles;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import org.jspecify.annotations.Nullable;

/**
 * Every mortar recipe in one place: what the bowl's contents grind into, or why they don't. {@link #grind} is pure
 * (parts in, product or refusal out; JUnit-tested); {@link #part} reads an item into a part.
 * A raw trim material counts exactly as unstyled, not glowing colored dust of it (user 2026-12-12), so "colored"
 * below means materials and colored dusts alike. Special dust has a style and no composition.
 * <ul>
 * <li>Blend: 1-8 colored = that many dusts in equal parts; a style stays only if every part has it, glow only if
 * every part glows.</li>
 * <li>Style and glow, in one grind: N colored + A additives of one style + S glow ink sacs = min(N, A * B) get the style
 * (replaces any; ceil(styled / B) additives used) and min(N, S) glow, overlapped (styled dusts glow first) so there are as few products as possible:
 * both, style only, glow only, plain. The colored blend first; unpaired additives and sacs come back.</li>
 * <li>B = what one additive or gem covers: 1, or {@link #CAPACITY} under the {@code easier_recipes} game rule;
 * k dusts take need(k) = ceil(k / B) of them.</li>
 * <li>Special from a gem: A additives of one {@code special} style + A stylish gems = A * B special dusts; no dust
 * needed, colored parts come back unchanged, sacs light the first min(A, S). Also: D colored dusts already of one
 * special style + need(D) gems = D special dusts of it, each keeping its glow (B = 1: exactly 1 dust + 1 gem).</li>
 * <li>Special restyle: D special dusts + additives of one {@code special} style + need(D) stylish gems (user
 * 2026-11-22); min(D, additives * B) are restyled with need(restyled) additives and gems; they never blend, so each
 * keeps its glow; sacs light the restyled ones first; unpaired dusts, additives, gems and sacs come back. Special dusts + sacs only = min of both glow, in their
 * own styles.</li>
 * </ul>
 * Bowl to refusal key, checked in this order:
 * <pre>
 * nothing                                                        EMPTY
 * anything the mortar can't use                                  CANNOT_GRIND
 * tuned dust with an additive, sac or gem                        TUNED
 * special dust, sacs, no additive or gem: any glowing dust       ALREADY_GLOWS
 *                                         any colored            SPECIAL_BLEND
 * special dust, additives: two styles                            STYLE_MIXED
 *                          any colored                           SPECIAL_BLEND
 *                          gems != need(special dusts)           SPECIAL_GEM
 *                          style not special                     SPECIAL_STYLE
 *                          a dust already has it                 SAME_STYLE
 *                          mixed old styles                      STYLED_RECOLOR
 *                          sacs and a glowing dust               ALREADY_GLOWS
 * gems + additives, no special dust: two styles                  STYLE_MIXED
 *                                    style not special           SPECIAL_STYLE
 *                                    gems != additives           SPECIAL_GEM
 *                                    sacs and a glowing dust     ALREADY_GLOWS
 * gems, no additive: not only D >= 1 dusts and need(D) gems      GEM_EXACT (B = 1: not exactly 1 + 1)
 *                    a dust tuned                                TUNED
 *                    not all colored in one special style        GEM_STYLE
 * additives, nothing colored                                     STYLE_EXACT
 * sacs, nothing colored                                          GLOW_EXACT
 * colored with additives/sacs: two styles                        STYLE_MIXED
 *                              sacs and a glowing dust           ALREADY_GLOWS
 *                              a dust already has the style      SAME_STYLE
 *                              mixed old styles                  STYLED_RECOLOR
 * blend: tuned dust                                              TUNED
 *        special dust                                            SPECIAL_BLEND
 *        styled with unstyled or another style                   STYLED_RECOLOR
 * </pre>
 * A result needs the knowledge of its style, glow and (special) the special level.
 */
public final class MortarRules {
	public static final int CAPACITY = 8;
	/** Grind clicks per item in the bowl. */
	public static final int STEPS_PER_ITEM = 2;

	private static final String KEY = "message.trimsgalore.mortar.";
	public static final String EMPTY = KEY + "empty";
	public static final String FULL = KEY + "full";
	public static final String CANNOT_GRIND = KEY + "cannot_grind";
	public static final String STYLE_EXACT = KEY + "style_exact";
	public static final String STYLE_MIXED = KEY + "style_mixed";
	public static final String GLOW_EXACT = KEY + "glow_exact";
	public static final String GEM_EXACT = KEY + "gem_exact";
	public static final String GEM_STYLE = KEY + "gem_style";
	public static final String SPECIAL_GEM = KEY + "special_gem";
	public static final String SPECIAL_STYLE = KEY + "special_style";
	public static final String SAME_STYLE = KEY + "same_style";
	public static final String ALREADY_GLOWS = KEY + "already_glows";
	public static final String TUNED = KEY + "tuned";
	public static final String SPECIAL_BLEND = KEY + "special_blend";
	public static final String STYLED_RECOLOR = KEY + "styled_recolor";
	/** Shared with the knowledge gate: "Needs knowledge %s". */
	public static final String KNOWLEDGE = "trimsgalore.knowledge.needed";

	private MortarRules() {
	}

	/** One item in the bowl, as the rules see it. */
	public sealed interface Part {
		/** An item that provides a trim material. */
		record Material(ResourceKey<TrimMaterial> material) implements Part {
		}

		/** Trimming dust: colored ({@code composition}), special (no composition, a style) and/or tuned. */
		record Dust(@Nullable DustComposition composition, Optional<Holder<TrimStyle>> style, boolean glow, boolean tuned) implements Part {
			boolean special() {
				return composition == null && !tuned;
			}
		}

		/** Some trim style's additive. */
		record Additive(Holder<TrimStyle> style) implements Part {
		}

		record GlowInk() implements Part {
		}

		record Gem() implements Part {
		}

		/** Anything the mortar can't use (named in the refusal). */
		record Other(Component name) implements Part {
		}
	}

	/** {@code count} dusts with this composition (null = special), style and glow. */
	public record Product(int count, @Nullable DustComposition composition, Optional<Holder<TrimStyle>> style, boolean glow) {
		public ItemStack toStack() {
			ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get(), count);
			if (composition != null) {
				dust.set(TrimsGaloreComponents.DUST.get(), composition);
			}
			if (style.isPresent() || glow) {
				dust.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style, glow));
			}
			return dust;
		}

		/** The knowledge level this dust needs: its style's, glow's and (no composition) special's. */
		public int level(KnowledgeLevels levels) {
			int needed = style.isPresent() ? levels.styleLevel() : 0;
			if (glow) {
				needed = Math.max(needed, levels.glowLevel());
			}
			if (composition == null) {
				needed = Math.max(needed, levels.specialLevel());
			}
			return needed;
		}
	}

	/** What grinding gives: dust, or a refusal (a translation key with its arguments) that consumes nothing. */
	public sealed interface Result {
		/**
		 * The dusts made (never empty; a styling grind's styled dust is first) and the indices, in the ground parts, of
		 * the items that come back unchanged.
		 */
		record Ok(List<Product> products, List<Integer> leftovers) implements Result {
			public Product product() {
				return products.getFirst();
			}
		}

		record Refused(String key, List<Object> args) implements Result {
			public Component message() {
				return Component.translatable(key, args.toArray());
			}
		}

		static Result refused(String key, Object... args) {
			return new Refused(key, List.of(args));
		}
	}

	/** Reads {@code stack} as a part; additives come from the style registry in {@code registries}. */
	public static Part part(ItemStack stack, HolderLookup.@Nullable Provider registries) {
		if (stack.is(TrimsGaloreItems.TRIMMING_DUST.get())) {
			DustComposition composition = stack.get(TrimsGaloreComponents.DUST.get());
			TrimStyleComponent style = stack.get(TrimsGaloreComponents.STYLE.get());
			Optional<Holder<TrimStyle>> styleHolder = style == null ? Optional.empty() : style.style();
			boolean tuned = stack.has(TrimsGaloreComponents.TUNED.get());
			if (composition == null && styleHolder.isEmpty() && !tuned) {
				return new Part.Other(stack.getHoverName()); // empty dust is not dust
			}
			return new Part.Dust(composition, styleHolder, style != null && style.glow(), tuned);
		}
		if (stack.is(TrimsGaloreItems.STYLISH_GEM.get())) {
			return new Part.Gem();
		}
		if (stack.is(Items.GLOW_INK_SAC)) {
			return new Part.GlowInk();
		}
		Holder<TrimMaterial> material = stack.get(DataComponents.PROVIDES_TRIM_MATERIAL);
		if (material != null) {
			Optional<ResourceKey<TrimMaterial>> key = material.unwrapKey();
			return key.<Part>map(Part.Material::new).orElseGet(() -> new Part.Other(stack.getHoverName()));
		}
		if (registries != null) {
			Optional<Holder<TrimStyle>> style = TrimStyles.byAdditive(registries, stack);
			if (style.isPresent()) {
				return new Part.Additive(style.get());
			}
		}
		return new Part.Other(stack.getHoverName());
	}

	/** Whether {@code stack} goes into the bowl at all (the block refuses anything the mortar can never use). */
	public static boolean accepts(ItemStack stack, HolderLookup.@Nullable Provider registries) {
		return !stack.isEmpty() && !(part(stack, registries) instanceof Part.Other);
	}

	/** Grind clicks the contents take. */
	public static int steps(int items) {
		return items * STEPS_PER_ITEM;
	}

	/** What {@code parts} grind into for a player of {@code knowledge} under {@code levels}, B = 1. */
	public static Result grind(List<Part> parts, KnowledgeLevels levels, int knowledge) {
		return grind(parts, levels, knowledge, 1);
	}

	/** As above, with one additive or gem covering {@code perBowl} dusts (B). */
	public static Result grind(List<Part> parts, KnowledgeLevels levels, int knowledge, int perBowl) {
		Result result = grind(parts, perBowl);
		if (result instanceof Result.Ok ok) {
			int needed = ok.products().stream().mapToInt(product -> product.level(levels)).max().orElse(0);
			if (knowledge < needed) {
				return Result.refused(KNOWLEDGE, needed);
			}
		}
		return result;
	}

	/** What {@code parts} grind into, ignoring knowledge, B = 1. */
	public static Result grind(List<Part> parts) {
		return grind(parts, 1);
	}

	/** As above, with one additive or gem covering {@code perBowl} dusts (B). */
	public static Result grind(List<Part> bowl, int perBowl) {
		if (bowl.isEmpty()) {
			return Result.refused(EMPTY);
		}
		// Same order, so leftover indices stay bowl indices.
		List<Part> parts = bowl.stream().map(part -> part instanceof Part.Material material
			? new Part.Dust(DustComposition.of(material.material()), Optional.empty(), false, false) : part).toList();
		List<Part.Dust> dusts = new ArrayList<>();
		List<Part.Additive> additives = new ArrayList<>();
		int sacs = 0;
		int gems = 0;
		for (Part part : parts) {
			switch (part) {
				case Part.Other other -> {
					return Result.refused(CANNOT_GRIND, other.name());
				}
				case Part.Dust dust -> dusts.add(dust);
				case Part.Additive additive -> additives.add(additive);
				case Part.GlowInk sac -> sacs++;
				case Part.Gem gem -> gems++;
				case Part.Material material -> throw new IllegalStateException("materials are normalized above");
			}
		}
		if ((!additives.isEmpty() || sacs > 0 || gems > 0) && dusts.stream().anyMatch(Part.Dust::tuned)) {
			return Result.refused(TUNED);
		}
		boolean special = dusts.stream().anyMatch(Part.Dust::special);
		if (!additives.isEmpty()) {
			Holder<TrimStyle> style = additives.getFirst().style();
			if (!additives.stream().allMatch(additive -> TrimStyles.same(style, additive.style()))) {
				return Result.refused(STYLE_MIXED);
			}
			if (special) {
				return restyleSpecial(parts, dusts, style, additives.size(), gems, sacs, perBowl);
			}
			if (gems > 0) {
				return gemStyle(parts, dusts, style, additives.size(), gems, sacs, perBowl);
			}
			return dusts.isEmpty() ? Result.refused(STYLE_EXACT) : mix(parts, dusts, style, additives.size(), sacs, perBowl);
		}
		if (gems > 0) {
			return special(parts.size(), gems, dusts, perBowl);
		}
		if (sacs > 0) {
			if (special) {
				return glowSpecial(parts, dusts, sacs);
			}
			return dusts.isEmpty() ? Result.refused(GLOW_EXACT) : mix(parts, dusts, null, 0, sacs, perBowl);
		}
		return blend(parts);
	}

	/** Colored dusts with additives (of {@code style}) and/or sacs: blend all, then style and glow min of each. */
	private static Result mix(List<Part> parts, List<Part.Dust> dusts, @Nullable Holder<TrimStyle> style, int additives, int sacs,
			int perBowl) {
		if (sacs > 0 && dusts.stream().anyMatch(Part.Dust::glow)) {
			return Result.refused(ALREADY_GLOWS);
		}
		if (style != null && anyHasStyle(dusts, style)) {
			return Result.refused(SAME_STYLE);
		}
		Optional<Holder<TrimStyle>> old = dusts.getFirst().style();
		if (!dusts.stream().allMatch(dust -> sameStyle(old, dust.style()))) {
			return Result.refused(STYLED_RECOLOR);
		}
		DustComposition blend = DustComposition.blend(dusts.stream().map(Part.Dust::composition).toList());
		boolean glow = dusts.stream().allMatch(Part.Dust::glow); // false whenever there are sacs
		int styled = Math.min(dusts.size(), additives * perBowl);
		int glowing = Math.min(dusts.size(), sacs);
		int both = Math.min(styled, glowing);
		Optional<Holder<TrimStyle>> added = Optional.ofNullable(style);
		List<Product> products = new ArrayList<>();
		add(products, both, blend, added, true);
		add(products, styled - both, blend, added, glow);
		add(products, glowing - both, blend, old, true);
		add(products, dusts.size() - Math.max(styled, glowing), blend, old, glow);
		return new Result.Ok(products, leftovers(parts, dusts.size(), Math.ceilDiv(styled, perBowl), 0, glowing));
	}

	/** Gems and additives, no special dust in the bowl: {@code perBowl} special dusts and one gem per additive; colored parts come back. */
	private static Result gemStyle(List<Part> parts, List<Part.Dust> dusts, Holder<TrimStyle> style, int additives, int gems, int sacs, int perBowl) {
		if (!style.value().special()) {
			return Result.refused(SPECIAL_STYLE);
		}
		if (gems != additives) {
			return Result.refused(SPECIAL_GEM);
		}
		if (sacs > 0 && dusts.stream().anyMatch(Part.Dust::glow)) {
			return Result.refused(ALREADY_GLOWS);
		}
		int made = additives * perBowl;
		int glowing = Math.min(made, sacs);
		List<Product> products = new ArrayList<>();
		add(products, glowing, null, Optional.of(style), true);
		add(products, made - glowing, null, Optional.of(style), false);
		return new Result.Ok(products, leftovers(parts, 0, additives, gems, glowing));
	}

	/** Styles the first special dusts (glowing and not stay apart), lighting them first; every unused item comes back. */
	private static Result restyleSpecial(List<Part> parts, List<Part.Dust> dusts, Holder<TrimStyle> style, int additives, int gems, int sacs,
			int perBowl) {
		if (!dusts.stream().allMatch(Part.Dust::special)) {
			return Result.refused(SPECIAL_BLEND);
		}
		// Gems are asked for every special dust in the bowl, paired or not.
		if (gems != Math.ceilDiv(dusts.size(), perBowl)) {
			return Result.refused(SPECIAL_GEM);
		}
		if (!style.value().special()) {
			return Result.refused(SPECIAL_STYLE);
		}
		if (anyHasStyle(dusts, style)) {
			return Result.refused(SAME_STYLE);
		}
		Optional<Holder<TrimStyle>> old = dusts.getFirst().style();
		if (!dusts.stream().allMatch(dust -> sameStyle(old, dust.style()))) {
			return Result.refused(STYLED_RECOLOR);
		}
		if (sacs > 0 && dusts.stream().anyMatch(Part.Dust::glow)) {
			return Result.refused(ALREADY_GLOWS);
		}
		int pairs = Math.min(dusts.size(), additives * perBowl);
		int lit = Math.min(pairs, sacs);
		Map<Boolean, Integer> byGlow = new LinkedHashMap<>();
		for (int i = 0; i < pairs; i++) {
			byGlow.merge(i < lit || dusts.get(i).glow(), 1, Integer::sum);
		}
		List<Product> products = new ArrayList<>();
		byGlow.forEach((glow, count) -> products.add(new Product(count, null, Optional.of(style), glow)));
		return new Result.Ok(products, leftovers(parts, pairs, Math.ceilDiv(pairs, perBowl), Math.ceilDiv(pairs, perBowl), lit));
	}

	/** Special dusts and sacs only: the first ones glow, each in its own style. */
	private static Result glowSpecial(List<Part> parts, List<Part.Dust> dusts, int sacs) {
		if (dusts.stream().anyMatch(Part.Dust::glow)) {
			return Result.refused(ALREADY_GLOWS);
		}
		if (!dusts.stream().allMatch(Part.Dust::special)) {
			return Result.refused(SPECIAL_BLEND);
		}
		int pairs = Math.min(dusts.size(), sacs);
		List<Holder<TrimStyle>> styles = new ArrayList<>();
		List<Integer> counts = new ArrayList<>();
		for (Part.Dust dust : dusts.subList(0, pairs)) {
			Holder<TrimStyle> style = dust.style().orElseThrow(); // special dust always has a style
			int at = -1;
			for (int j = 0; j < styles.size(); j++) {
				if (TrimStyles.same(styles.get(j), style)) {
					at = j;
				}
			}
			if (at < 0) {
				styles.add(style);
				counts.add(1);
			} else {
				counts.set(at, counts.get(at) + 1);
			}
		}
		List<Product> products = new ArrayList<>();
		for (int j = 0; j < styles.size(); j++) {
			products.add(new Product(counts.get(j), null, Optional.of(styles.get(j)), true));
		}
		return new Result.Ok(products, leftovers(parts, pairs, 0, 0, pairs));
	}

	private static void add(List<Product> products, int count, @Nullable DustComposition composition,
			Optional<Holder<TrimStyle>> style, boolean glow) {
		if (count > 0) {
			products.add(new Product(count, composition, style, glow));
		}
	}

	/** The bowl indices beyond the first {@code dusts}, {@code additives}, {@code gems} and {@code sacs} of each kind. */
	private static List<Integer> leftovers(List<Part> parts, int dusts, int additives, int gems, int sacs) {
		List<Integer> leftovers = new ArrayList<>();
		for (int i = 0; i < parts.size(); i++) {
			boolean used = switch (parts.get(i)) {
				case Part.Dust dust -> dusts-- > 0;
				case Part.Additive additive -> additives-- > 0;
				case Part.Gem gem -> gems-- > 0;
				case Part.GlowInk sac -> sacs-- > 0;
				case Part.Material material -> throw new IllegalStateException("materials are normalized in grind()");
				case Part.Other other -> throw new IllegalStateException("grind() refuses these");
			};
			if (!used) {
				leftovers.add(i);
			}
		}
		return leftovers;
	}

	private static boolean anyHasStyle(List<Part.Dust> dusts, Holder<TrimStyle> style) {
		return dusts.stream().anyMatch(dust -> dust.style().isPresent() && TrimStyles.same(dust.style().get(), style));
	}

	private static boolean sameStyle(Optional<Holder<TrimStyle>> a, Optional<Holder<TrimStyle>> b) {
		return a.isPresent() ? b.isPresent() && TrimStyles.same(a.get(), b.get()) : b.isEmpty();
	}

	/** Gems, no additive: colored dusts of one special style become special dust. */
	private static Result special(int size, int gems, List<Part.Dust> dusts, int perBowl) {
		// At B = 1 this stays one dust a grind.
		if (dusts.isEmpty() || size != dusts.size() + gems || gems != Math.ceilDiv(dusts.size(), perBowl)
				|| perBowl == 1 && dusts.size() != 1) {
			return Result.refused(GEM_EXACT);
		}
		if (dusts.stream().anyMatch(Part.Dust::tuned)) {
			return Result.refused(TUNED);
		}
		if (!dusts.stream().allMatch(dust -> dust.composition() != null && dust.style().isPresent() && dust.style().get().value().special()
				&& sameStyle(dusts.getFirst().style(), dust.style()))) {
			return Result.refused(GEM_STYLE);
		}
		Map<Boolean, Integer> byGlow = new LinkedHashMap<>();
		dusts.forEach(dust -> byGlow.merge(dust.glow(), 1, Integer::sum));
		List<Product> products = new ArrayList<>();
		byGlow.forEach((glow, count) -> products.add(new Product(count, null, dusts.getFirst().style(), glow)));
		return new Result.Ok(products, List.of());
	}

	private static Result blend(List<Part> parts) {
		List<DustComposition> compositions = new ArrayList<>();
		Holder<TrimStyle> shared = null;
		boolean anyStyled = false;
		boolean allSameStyle = true;
		boolean allGlow = true;
		for (Part part : parts) {
			Part.Dust dust = (Part.Dust) part; // grind() routed every other kind elsewhere
			if (dust.tuned()) {
				return Result.refused(TUNED);
			}
			if (dust.composition() == null) {
				return Result.refused(SPECIAL_BLEND);
			}
			allGlow &= dust.glow();
			if (dust.style().isEmpty()) {
				allSameStyle = false;
			} else {
				anyStyled = true;
				if (shared != null && !TrimStyles.same(shared, dust.style().get())) {
					allSameStyle = false;
				} else {
					shared = dust.style().get();
				}
			}
			compositions.add(dust.composition());
		}
		if (anyStyled && !allSameStyle) {
			return Result.refused(STYLED_RECOLOR);
		}
		return ok(parts.size(), DustComposition.blend(compositions), Optional.ofNullable(anyStyled ? shared : null), allGlow);
	}

	private static Result ok(int count, @Nullable DustComposition composition, Optional<Holder<TrimStyle>> style, boolean glow) {
		return new Result.Ok(List.of(new Product(count, composition, style, glow)), List.of());
	}
}
