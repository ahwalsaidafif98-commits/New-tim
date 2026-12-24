package io.github.mackle449.trimsgalore.mortar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevels;
import io.github.mackle449.trimsgalore.mortar.MortarRules.Part;
import io.github.mackle449.trimsgalore.mortar.MortarRules.Product;
import io.github.mackle449.trimsgalore.mortar.MortarRules.Result;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The mortar's contents -> result rules: each recipe, each refusal, and the knowledge gate. */
class MortarRulesTest {
	private static Holder<TrimStyle> magmatic; // special-capable
	private static Holder<TrimStyle> twinkling; // not special
	private static final KnowledgeLevels LEVELS = new KnowledgeLevels(
		Optional.of(10), Optional.of(2), Optional.of(3), Map.of());

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		MappedRegistry<TrimStyle> registry = new MappedRegistry<>(TrimStyle.KEY, Lifecycle.stable());
		magmatic = Registry.registerForHolder(registry, TrimsGalore.id("magmatic"),
			new TrimStyle(Ingredient.of(Items.MAGMA_CREAM), new StyleEffect.Magmatic(), Component.literal("Magmatic"), true));
		twinkling = Registry.registerForHolder(registry, TrimsGalore.id("twinkling"),
			new TrimStyle(Ingredient.of(Items.AMETHYST_SHARD), new StyleEffect.Twinkling(), Component.literal("Twinkling"), false));
		registry.freeze(); // binds the holders' values
	}

	private static Part material(ResourceKey<TrimMaterial> material) {
		return new Part.Material(material);
	}

	private static Part.Dust dust(ResourceKey<TrimMaterial> material, Holder<TrimStyle> style, boolean glow) {
		return new Part.Dust(DustComposition.of(material), Optional.ofNullable(style), glow, false);
	}

	private static Part.Dust special(Holder<TrimStyle> style) {
		return new Part.Dust(null, Optional.of(style), false, false);
	}

	private static final Part.Dust TUNED = new Part.Dust(null, Optional.empty(), false, true);
	private static final Part GEM = new Part.Gem();
	private static final Part SAC = new Part.GlowInk();

	private static Part additive(Holder<TrimStyle> style) {
		return new Part.Additive(style);
	}

	private static Product ok(Part... parts) {
		return assertInstanceOf(Result.Ok.class, MortarRules.grind(List.of(parts))).product();
	}

	@Test
	void easierRecipesCoverABowl() {
		Part gold = dust(TrimMaterials.GOLD, null, false);
		Part cream = additive(magmatic);
		assertEquals(8, bowl(gold, gold, gold, gold, gold, gold, gold, gold, cream).product().count());
		Result.Ok spare = bowl(gold, gold, gold, cream, cream);
		assertEquals(3, spare.product().count());
		assertEquals(List.of(4), spare.leftovers());
		assertEquals(8, bowl(cream, GEM).product().count());
		assertEquals(2, bowl(special(twinkling), special(twinkling), cream, GEM).product().count());
		Part.Dust styled = dust(TrimMaterials.GOLD, magmatic, false);
		assertEquals(7, bowl(styled, styled, styled, styled, styled, styled, styled, GEM).product().count());
	}

	private static Result.Ok bowl(Part... parts) {
		return assertInstanceOf(Result.Ok.class, MortarRules.grind(List.of(parts), 8));
	}

	private static String refusal(Part... parts) {
		return assertInstanceOf(Result.Refused.class, MortarRules.grind(List.of(parts))).key();
	}

	@Test
	void blendMakesOneDustPerPart() {
		Product p = ok(material(TrimMaterials.GOLD), material(TrimMaterials.GOLD), material(TrimMaterials.GOLD), material(TrimMaterials.DIAMOND));
		assertEquals(4, p.count());
		assertEquals(630, p.composition().weights().get(TrimMaterials.GOLD));
		assertEquals(210, p.composition().weights().get(TrimMaterials.DIAMOND));
		assertTrue(p.style().isEmpty());
		assertFalse(p.glow());
		assertEquals(8, ok(material(TrimMaterials.GOLD), material(TrimMaterials.GOLD), material(TrimMaterials.GOLD), material(TrimMaterials.GOLD),
			material(TrimMaterials.GOLD), material(TrimMaterials.GOLD), material(TrimMaterials.GOLD), material(TrimMaterials.GOLD)).count());
	}

	@Test
	void styledDustOnlyBlendsWithTheSameStyle() {
		Product same = ok(dust(TrimMaterials.GOLD, magmatic, true), dust(TrimMaterials.DIAMOND, magmatic, true));
		assertEquals(Optional.of(magmatic), same.style());
		assertTrue(same.glow());
		assertFalse(ok(dust(TrimMaterials.GOLD, magmatic, true), dust(TrimMaterials.DIAMOND, magmatic, false)).glow());
		assertEquals(MortarRules.STYLED_RECOLOR, refusal(dust(TrimMaterials.GOLD, magmatic, false), material(TrimMaterials.DIAMOND)));
		assertEquals(MortarRules.STYLED_RECOLOR, refusal(dust(TrimMaterials.GOLD, magmatic, false), dust(TrimMaterials.DIAMOND, null, false)));
		assertEquals(MortarRules.STYLED_RECOLOR, refusal(dust(TrimMaterials.GOLD, magmatic, false), dust(TrimMaterials.DIAMOND, twinkling, false)));
	}

	@Test
	void glowIsNotAStyleForBlending() {
		Product p = ok(dust(TrimMaterials.GOLD, null, true), dust(TrimMaterials.DIAMOND, null, true));
		assertTrue(p.style().isEmpty());
		assertTrue(p.glow());
		Product mixed = ok(dust(TrimMaterials.GOLD, null, true), dust(TrimMaterials.DIAMOND, null, false), material(TrimMaterials.IRON));
		assertTrue(mixed.style().isEmpty());
		assertFalse(mixed.glow());
	}

	@Test
	void styleReplacesTheStyleAndKeepsCompositionAndGlow() {
		Product p = ok(dust(TrimMaterials.GOLD, twinkling, true), additive(magmatic));
		assertEquals(1, p.count());
		assertEquals(DustComposition.of(TrimMaterials.GOLD), p.composition());
		assertEquals(Optional.of(magmatic), p.style());
		assertTrue(p.glow());
	}

	@Test
	void restylingSpecialDustCostsAGemAndNeedsASpecialStyle() {
		Product p = ok(special(slimeSpecial()), additive(magmatic), GEM);
		assertNull(p.composition());
		assertEquals(Optional.of(magmatic), p.style());
		assertEquals(MortarRules.SPECIAL_GEM, refusal(special(magmatic), additive(magmatic)));
		assertEquals(MortarRules.SPECIAL_STYLE, refusal(special(magmatic), additive(twinkling), GEM));
	}

	/** A second special-capable style, so a special dust can be restyled to magmatic. */
	private static Holder<TrimStyle> slimeSpecial() {
		return Holder.direct(new TrimStyle(Ingredient.of(Items.SLIME_BALL), new StyleEffect.Slime(), Component.literal("Slime"), true));
	}

	private static Result.Ok grind(Part... parts) {
		return assertInstanceOf(Result.Ok.class, MortarRules.grind(List.of(parts)));
	}

	private static Product product(int count, DustComposition composition, Holder<TrimStyle> style, boolean glow) {
		return new Product(count, composition, Optional.ofNullable(style), glow);
	}

	@Test
	void eachAdditiveStylesOneDustAndTheUnpairedComeBack() {
		Part gold = dust(TrimMaterials.GOLD, null, false);
		Part cream = additive(magmatic);
		DustComposition composition = DustComposition.of(TrimMaterials.GOLD);

		Result.Ok even = grind(gold, gold, cream, cream);
		assertEquals(List.of(product(2, composition, magmatic, false)), even.products());
		assertEquals(List.of(), even.leftovers());

		Result.Ok moreDust = grind(gold, gold, gold, cream, cream);
		assertEquals(List.of(product(2, composition, magmatic, false), product(1, composition, null, false)), moreDust.products());
		assertEquals(List.of(), moreDust.leftovers());

		Result.Ok moreCream = grind(cream, gold, cream, gold, cream);
		assertEquals(List.of(product(2, composition, magmatic, false)), moreCream.products());
		assertEquals(List.of(4), moreCream.leftovers());
	}

	@Test
	void differentPalettesBlendBeforeStyling() {
		DustComposition blend = DustComposition.blend(List.of(DustComposition.of(TrimMaterials.IRON), DustComposition.of(TrimMaterials.GOLD)));
		Part iron = dust(TrimMaterials.IRON, null, true);
		Part gold = dust(TrimMaterials.GOLD, null, true);
		assertEquals(List.of(product(2, blend, magmatic, true)), grind(iron, gold, additive(magmatic), additive(magmatic)).products());
		// The unpaired dust comes out as the blend, unstyled.
		assertEquals(List.of(product(1, blend, magmatic, true), product(1, blend, null, true)),
			grind(iron, gold, additive(magmatic)).products());
		// Glow only if every dust glows (as in a blend).
		assertFalse(grind(iron, dust(TrimMaterials.GOLD, null, false), additive(magmatic)).product().glow());
		// Dusts sharing a style restyle together; the unpaired one keeps it.
		assertEquals(List.of(product(1, blend, magmatic, false), product(1, blend, twinkling, false)),
			grind(dust(TrimMaterials.IRON, twinkling, false), dust(TrimMaterials.GOLD, twinkling, false), additive(magmatic)).products());
	}

	@Test
	void stylingSeveralDustsRefusesMixedStyles() {
		Part plain = dust(TrimMaterials.GOLD, null, false);
		Part twinkle = dust(TrimMaterials.GOLD, twinkling, false);
		Part cream = additive(magmatic);
		assertEquals(MortarRules.STYLE_MIXED, refusal(plain, plain, cream, additive(twinkling)));
		assertEquals(MortarRules.STYLED_RECOLOR, refusal(plain, twinkle, cream, cream));
		assertEquals(MortarRules.STYLED_RECOLOR, refusal(dust(TrimMaterials.GOLD, slimeSpecial(), false), twinkle, cream));
		assertEquals(MortarRules.SAME_STYLE, refusal(plain, dust(TrimMaterials.IRON, magmatic, false), cream, cream));
		assertEquals(MortarRules.TUNED, refusal(plain, TUNED, cream));
	}

	@Test
	void eachSpecialDustNeedsItsOwnGem() {
		Holder<TrimStyle> slime = slimeSpecial();
		Part plain = special(slime);
		Part lit = new Part.Dust(null, Optional.of(slime), true, false);
		Part cream = additive(magmatic);
		assertEquals(List.of(product(2, null, magmatic, false)), grind(plain, plain, cream, cream, GEM, GEM).products());
		assertEquals(MortarRules.SPECIAL_GEM, refusal(plain, plain, cream, cream, GEM));
		assertEquals(MortarRules.SPECIAL_GEM, refusal(plain, cream, cream, GEM, GEM));
		assertEquals(MortarRules.SPECIAL_BLEND, refusal(plain, dust(TrimMaterials.GOLD, slime, false), cream, GEM));
		// Special dusts never blend: each keeps its glow.
		assertEquals(List.of(product(1, null, magmatic, true), product(1, null, magmatic, false)),
			grind(lit, plain, cream, cream, GEM, GEM).products());
		// The unpaired special dust and its gem come back unchanged.
		Result.Ok moreDust = grind(plain, lit, cream, GEM, GEM);
		assertEquals(List.of(product(1, null, magmatic, false)), moreDust.products());
		assertEquals(List.of(1, 4), moreDust.leftovers());
		assertEquals(List.of(2), grind(plain, cream, cream, GEM).leftovers());
	}

	@Test
	void knowledgeGatesASeveralDustGrind() {
		List<Part> parts = List.of(dust(TrimMaterials.GOLD, null, false), dust(TrimMaterials.IRON, null, false), additive(magmatic));
		assertInstanceOf(Result.Refused.class, MortarRules.grind(parts, LEVELS, 9));
		assertInstanceOf(Result.Ok.class, MortarRules.grind(parts, LEVELS, 10));
	}

	@Test
	void glowLightsTheSameDust() {
		Product p = ok(dust(TrimMaterials.EMERALD, magmatic, false), SAC);
		assertEquals(1, p.count());
		assertEquals(DustComposition.of(TrimMaterials.EMERALD), p.composition());
		assertEquals(Optional.of(magmatic), p.style());
		assertTrue(p.glow());
		assertTrue(ok(special(magmatic), SAC).glow()); // special dust can glow too
	}

	@Test
	void severalDustsAndSacsGlowMinOfBothLikeStyling() {
		Part gold = dust(TrimMaterials.GOLD, null, false);
		Part iron = dust(TrimMaterials.IRON, null, false);
		DustComposition blend = DustComposition.blend(List.of(DustComposition.of(TrimMaterials.GOLD), DustComposition.of(TrimMaterials.IRON)));
		assertEquals(List.of(product(2, blend, null, true)), grind(gold, iron, SAC, SAC).products());
		Result.Ok three = grind(gold, iron, gold, SAC);
		assertEquals(2, three.products().size());
		assertEquals(1, three.products().get(0).count());
		assertTrue(three.products().get(0).glow());
		assertEquals(2, three.products().get(1).count());
		assertFalse(three.products().get(1).glow());
		assertEquals(three.products().get(0).composition(), three.products().get(1).composition());
		Result.Ok sacs = grind(gold, SAC, SAC, SAC);
		assertEquals(List.of(product(1, DustComposition.of(TrimMaterials.GOLD), null, true)), sacs.products());
		assertEquals(List.of(2, 3), sacs.leftovers());
		Holder<TrimStyle> slime = slimeSpecial();
		assertEquals(List.of(product(1, null, magmatic, true), product(1, null, slime, true)),
			grind(special(magmatic), special(slime), SAC, SAC).products());
		Result.Ok partial = grind(special(magmatic), special(slime), SAC);
		assertEquals(List.of(product(1, null, magmatic, true)), partial.products());
		assertEquals(List.of(1), partial.leftovers());
		assertEquals(MortarRules.STYLED_RECOLOR, refusal(dust(TrimMaterials.GOLD, magmatic, false), iron, SAC, SAC));
		assertEquals(MortarRules.STYLED_RECOLOR, refusal(dust(TrimMaterials.GOLD, magmatic, false), dust(TrimMaterials.IRON, twinkling, false), SAC, SAC));
		assertEquals(MortarRules.SPECIAL_BLEND, refusal(special(magmatic), gold, SAC, SAC));
		assertEquals(MortarRules.ALREADY_GLOWS, refusal(gold, dust(TrimMaterials.IRON, null, true), SAC, SAC));
		assertEquals(MortarRules.GEM_EXACT, refusal(gold, SAC, GEM));
		assertEquals(MortarRules.TUNED, refusal(gold, TUNED, SAC));
	}

	@Test
	void gemWashesStyledColoredDustIntoSpecialDust() {
		Product p = ok(dust(TrimMaterials.DIAMOND, magmatic, true), GEM);
		assertNull(p.composition());
		assertEquals(Optional.of(magmatic), p.style());
		assertTrue(p.glow());
	}

	@Test
	void eachRefusalSaysWhy() {
		assertEquals(MortarRules.EMPTY, refusal());
		assertEquals(MortarRules.CANNOT_GRIND, refusal(material(TrimMaterials.GOLD), new Part.Other(Component.literal("Stick"))));
		assertEquals(MortarRules.STYLE_EXACT, refusal(additive(magmatic)));
		assertEquals(MortarRules.STYLE_MIXED, refusal(dust(TrimMaterials.GOLD, null, false), additive(magmatic), additive(twinkling)));
		assertEquals(MortarRules.STYLE_EXACT, refusal(additive(magmatic), SAC));
		assertEquals(MortarRules.SAME_STYLE, refusal(dust(TrimMaterials.GOLD, magmatic, false), additive(magmatic)));
		assertEquals(MortarRules.GLOW_EXACT, refusal(SAC));
		assertEquals(MortarRules.GEM_EXACT, refusal(special(magmatic), GEM, SAC));
		assertEquals(MortarRules.ALREADY_GLOWS, refusal(dust(TrimMaterials.GOLD, null, true), SAC));
		assertEquals(MortarRules.GEM_EXACT, refusal(GEM));
		assertEquals(MortarRules.GEM_EXACT, refusal(dust(TrimMaterials.GOLD, magmatic, false), GEM, GEM));
		assertEquals(MortarRules.GEM_STYLE, refusal(dust(TrimMaterials.GOLD, null, false), GEM));
		assertEquals(MortarRules.GEM_STYLE, refusal(dust(TrimMaterials.GOLD, twinkling, false), GEM));
		assertEquals(MortarRules.GEM_STYLE, refusal(special(magmatic), GEM));
		assertEquals(MortarRules.SPECIAL_BLEND, refusal(special(magmatic), material(TrimMaterials.GOLD)));
		for (Part[] tuned : List.of(new Part[] {TUNED}, new Part[] {TUNED, SAC}, new Part[] {TUNED, additive(magmatic)}, new Part[] {TUNED, GEM})) {
			assertEquals(MortarRules.TUNED, refusal(tuned));
		}
	}

	@Test
	void knowledgeGatesTheResultsStyleGlowAndSpecial() {
		List<Part> styling = List.of(dust(TrimMaterials.GOLD, null, false), additive(magmatic));
		Result refused = MortarRules.grind(styling, LEVELS, 9);
		assertEquals(MortarRules.KNOWLEDGE, assertInstanceOf(Result.Refused.class, refused).key());
		assertEquals(List.of(10), ((Result.Refused) refused).args());
		assertInstanceOf(Result.Ok.class, MortarRules.grind(styling, LEVELS, 10));
		assertInstanceOf(Result.Refused.class, MortarRules.grind(List.of(dust(TrimMaterials.GOLD, null, false), SAC), LEVELS, 1));
		assertInstanceOf(Result.Ok.class, MortarRules.grind(List.of(dust(TrimMaterials.GOLD, null, false), SAC), LEVELS, 2));
		List<Part> gem = List.of(dust(TrimMaterials.GOLD, slimeSpecial(), false), GEM); // any style needs the group level
		assertEquals(List.of(10), assertInstanceOf(Result.Refused.class, MortarRules.grind(gem, LEVELS, 2)).args());
		assertInstanceOf(Result.Ok.class, MortarRules.grind(List.of(material(TrimMaterials.GOLD)), LEVELS, 0));
		// A refusal of the contents wins over knowledge (nothing to gate).
		assertEquals(MortarRules.EMPTY, assertInstanceOf(Result.Refused.class, MortarRules.grind(List.of(), LEVELS, 0)).key());
	}

	@Test
	void materialsStyleAndGlowLikePlainDust() {
		Part gold = material(TrimMaterials.GOLD);
		Part cream = additive(magmatic);
		DustComposition g = DustComposition.of(TrimMaterials.GOLD);
		check(List.of(product(1, g, magmatic, false), product(1, g, null, false)), List.of(), gold, gold, cream);
		check(List.of(product(1, g, magmatic, false), product(1, g, null, false)), List.of(), gold, dust(TrimMaterials.GOLD, null, false), cream);
		check(List.of(product(1, g, null, true), product(1, g, null, false)), List.of(), gold, gold, SAC);
	}

	@Test
	void styleAndGlowOverlapInOneGrind() {
		Part gold = material(TrimMaterials.GOLD);
		Part cream = additive(magmatic);
		DustComposition g = DustComposition.of(TrimMaterials.GOLD);
		check(List.of(product(1, g, magmatic, true), product(1, g, magmatic, false), product(1, g, null, false)), List.of(),
			gold, gold, gold, cream, cream, SAC);
		check(List.of(product(1, g, magmatic, true), product(1, g, null, true), product(1, g, null, false)), List.of(),
			gold, gold, gold, cream, SAC, SAC);
		check(List.of(product(1, g, magmatic, true)), List.of(2, 4), gold, cream, cream, SAC, SAC);
		assertEquals(MortarRules.ALREADY_GLOWS, refusal(dust(TrimMaterials.GOLD, null, true), cream, SAC));
		List<Part> both = List.of(gold, cream, SAC);
		assertInstanceOf(Result.Refused.class, MortarRules.grind(both, LEVELS, 9));
		assertInstanceOf(Result.Ok.class, MortarRules.grind(both, LEVELS, 10));
	}

	@Test
	void gemAndAdditiveMakeSpecialDustWithoutDust() {
		Part cream = additive(magmatic);
		check(List.of(product(1, null, magmatic, false)), List.of(), cream, GEM);
		check(List.of(product(2, null, magmatic, false)), List.of(), cream, cream, GEM, GEM);
		check(List.of(product(1, null, magmatic, false)), List.of(0), material(TrimMaterials.GOLD), cream, GEM);
		check(List.of(product(1, null, magmatic, true)), List.of(), cream, GEM, SAC);
		check(List.of(product(1, null, magmatic, true), product(1, null, magmatic, false)), List.of(), cream, cream, GEM, GEM, SAC);
		assertEquals(MortarRules.SPECIAL_GEM, refusal(cream, cream, GEM));
		assertEquals(MortarRules.SPECIAL_STYLE, refusal(additive(twinkling), GEM));
		assertEquals(MortarRules.STYLE_MIXED, refusal(cream, additive(twinkling), GEM, GEM));
		assertEquals(MortarRules.ALREADY_GLOWS, refusal(dust(TrimMaterials.GOLD, null, true), cream, GEM, SAC));
	}

	@Test
	void specialRestyleTakesSacs() {
		Part plain = special(slimeSpecial());
		Holder<TrimStyle> slime = ((Part.Dust) plain).style().orElseThrow();
		Part cream = additive(magmatic);
		Part other = special(slime);
		check(List.of(product(1, null, magmatic, true), product(1, null, magmatic, false)), List.of(),
			plain, other, cream, cream, GEM, GEM, SAC);
		check(List.of(product(1, null, magmatic, true)), List.of(1, 4, 6), plain, other, cream, GEM, GEM, SAC, SAC);
		assertEquals(MortarRules.ALREADY_GLOWS, refusal(new Part.Dust(null, Optional.of(slime), true, false), cream, GEM, SAC));
	}

	@Test
	void specialDustRefusals() {
		Part plain = special(slimeSpecial());
		Part lit = new Part.Dust(null, Optional.of(slimeSpecial()), true, false);
		Part cream = additive(magmatic);
		assertEquals(MortarRules.ALREADY_GLOWS, refusal(lit, SAC));
		assertEquals(MortarRules.STYLE_MIXED, refusal(plain, cream, additive(twinkling), GEM));
		assertEquals(MortarRules.SAME_STYLE, refusal(special(magmatic), cream, GEM));
		assertEquals(MortarRules.STYLED_RECOLOR, refusal(plain, special(twinkling), cream, GEM, GEM));
	}

	private static void check(List<Product> products, List<Integer> leftovers, Part... parts) {
		Result.Ok result = grind(parts);
		assertEquals(products, result.products());
		assertEquals(leftovers, result.leftovers());
	}

	@Test
	void stepsAreTwoPerItem() {
		assertEquals(16, MortarRules.steps(MortarRules.CAPACITY));
		assertEquals(2, MortarRules.steps(1));
	}
}
