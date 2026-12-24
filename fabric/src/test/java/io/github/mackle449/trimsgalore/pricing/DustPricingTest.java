package io.github.mackle449.trimsgalore.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.trim.Oklab;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The tuner's price. Numbers are pinned against the workbench ({@code tools/pricing-fixtures.mjs}). */
class DustPricingTest {
	private static PigmentTable vanilla;
	private static Holder<TrimStyle> style;

	@BeforeAll
	static void load() throws IOException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		List<Pigment> pigments = new ArrayList<>();
		for (Identifier material : PigmentGeneratorTest.ALL) {
			try (InputStream in = DustPricingTest.class.getResourceAsStream(
					PigmentGeneratorTest.resourceDir(material) + material.getPath() + ".json")) {
				pigments.add(Pigment.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(new InputStreamReader(in))).getOrThrow());
			}
		}
		vanilla = PigmentTable.of(pigments);
		style = Holder.direct(new TrimStyle(Ingredient.of(Items.SLIME_BALL), new StyleEffect.Slime(), Component.literal("Slime")));
	}

	private static Identifier id(String path) {
		return Identifier.withDefaultNamespace(path);
	}

	private static DustDesign design(List<Integer> shades) {
		return new DustDesign(shades, Optional.empty(), false);
	}

	/** Eight copies of one shade. */
	private static List<Integer> flat(int argb) {
		return Collections.nCopies(8, argb);
	}

	private static List<Integer> palette(String material) throws IOException {
		return Arrays.stream(PigmentGeneratorTest.vanillaPalette(material)).boxed().toList();
	}

	private static List<Integer> palette(Identifier material) throws IOException {
		return Arrays.stream(PigmentGeneratorTest.palette(material)).boxed().toList();
	}

	private static DustTuning tolerance(double tolerance) {
		DustTuning d = DustTuning.DEFAULT;
		return new DustTuning(d.itemsPerMaterial(), tolerance, d.maxPigments(), d.maxCount(), d.additiveCount(), d.glowItem(), d.glowCount(),
			d.baseItem(), d.baseCount(), d.mixLightness());
	}

	private static DustBill price(DustDesign design, int count) {
		return DustPricing.price(design, count, vanilla, DustTuning.DEFAULT);
	}

	private static Pigment pigment(String material, int argb) {
		double[] lab = Oklab.fromArgb(argb);
		return new Pigment(Identifier.parse(material), Collections.nCopies(8, new Pigment.Lab(lab[0], lab[1], lab[2])));
	}

	// ---- materials ----------------------------------------------------------------------------------------

	@Test
	void aPureVanillaPaletteCostsOnlyThatMaterialAndOneGem() throws IOException {
		List<Integer> gold = palette("gold");
		DustBill bill = price(design(gold), 1);
		assertEquals(Map.of(id("gold"), 1), bill.materials());
		assertEquals(0, bill.additive());
		assertEquals(0, bill.glowInk());
		assertEquals(1, bill.base());
		assertEquals(Identifier.parse("trimsgalore:stylish_gem"), DustTuning.DEFAULT.baseItem());
		bill.picks().forEach(p -> assertEquals(Map.of(id("gold"), 1.0), p));
	}

	@Test
	void everyPaletteCostsOnlyItself() throws IOException {
		for (Identifier material : PigmentGeneratorTest.ALL) {
			DustBill bill = price(design(palette(material)), 1);
			assertEquals(Map.of(material, 1), bill.materials(), material.toString());
		}
	}

	@Test
	void aColorBetweenTwoOfOneMaterialsShadesStaysThatMaterial() throws IOException {
		List<Integer> gold = palette("gold");
		double[] a = Oklab.fromArgb(gold.get(3));
		double[] b = Oklab.fromArgb(gold.get(5));
		int between = Oklab.toArgb((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2); // lightness counts in the price
		assertEquals(Map.of(id("gold"), 1), price(design(flat(between)), 1).materials());
	}

	@Test
	void aMixOfTwoMaterialsCostsOneOfEachAndTheHoverMapSumsToOne() {
		int red = 0xFFC02020;
		int blue = 0xFF2040C0;
		PigmentTable two = PigmentTable.of(List.of(pigment("t:red", red), pigment("t:blue", blue)));
		double[] r = Oklab.fromArgb(red);
		double[] b = Oklab.fromArgb(blue);
		int target = Oklab.toArgb(r[0] + 0.3 * (b[0] - r[0]), r[1] + 0.3 * (b[1] - r[1]), r[2] + 0.3 * (b[2] - r[2]));
		DustBill bill = DustPricing.price(design(flat(target)), 3, two, DustTuning.DEFAULT);
		assertEquals(Map.of(Identifier.parse("t:red"), 3, Identifier.parse("t:blue"), 3), bill.materials());
		for (Map<Identifier, Double> pick : bill.picks()) {
			assertEquals(1.0, pick.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
			assertEquals(0.7, pick.get(Identifier.parse("t:red")), 0.02);
		}
	}

	@Test
	void easierRecipesChargePerCraft() {
		PigmentTable one = PigmentTable.of(List.of(pigment("t:red", 0xFFC02020)));
		Holder<TrimStyle> style = Holder.direct(new TrimStyle(Ingredient.of(Items.MAGMA_CREAM), new StyleEffect.Slime(), Component.literal("S"), false));
		DustDesign design = new DustDesign(flat(0xFFC02020), Optional.of(style), false);
		DustBill bill = DustPricing.price(design, 8, one, DustTuning.DEFAULT.withPerCraft(true));
		assertEquals(Map.of(Identifier.parse("t:red"), 1), bill.materials());
		assertEquals(1, bill.additive());
	}

	/** A pigment whose 8 shades drift from its color toward a chroma point (no duplicate points: triples need 3 materials among the 12 nearest). */
	private static Pigment drifting(String material, int argb, double toA, double toB) {
		double[] lab = Oklab.fromArgb(argb);
		List<Pigment.Lab> shades = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			double t = 0.9 * i / 8;
			shades.add(new Pigment.Lab(lab[0], lab[1] + (toA - lab[1]) * t, lab[2] + (toB - lab[2]) * t));
		}
		return new Pigment(Identifier.parse(material), shades);
	}

	@Test
	void aThreeWayColorIsPricedFromAtMostTwoMaterials() {
		double[] r = Oklab.fromArgb(0xFFD02020);
		double[] g = Oklab.fromArgb(0xFF20A030);
		double[] b = Oklab.fromArgb(0xFF2030D0);
		double ca = (r[1] + g[1] + b[1]) / 3;
		double cb = (r[2] + g[2] + b[2]) / 3;
		PigmentTable three = PigmentTable.of(List.of(drifting("t:red", 0xFFD02020, ca, cb), drifting("t:green", 0xFF20A030, ca, cb),
			drifting("t:blue", 0xFF2030D0, ca, cb)));
		int center = Oklab.toArgb(0.6, ca, cb);
		DustBill bill = DustPricing.price(design(flat(center)), 1, three, tolerance(0));
		assertTrue(bill.materials().size() <= 2, "the price has no triples: " + bill.materials());
	}

	// ---- the workbench's numbers (fixtures from tools/pricing-fixtures.mjs) -------------------------------------

	private static List<JsonObject> fixtures() throws IOException {
		try (InputStream in = DustPricingTest.class.getResourceAsStream("/pricing/workbench_fixtures.json")) {
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject();
			List<JsonObject> out = new ArrayList<>();
			for (JsonElement e : root.getAsJsonArray("cases")) {
				out.add(e.getAsJsonObject());
			}
			return out;
		}
	}

	private static List<Integer> shadesOf(JsonObject c) {
		List<Integer> out = new ArrayList<>();
		for (JsonElement e : c.getAsJsonArray("shades")) {
			out.add(e.getAsInt());
		}
		return out;
	}

	private static List<Identifier> idsOf(JsonArray array) {
		List<Identifier> out = new ArrayList<>();
		for (JsonElement e : array) {
			out.add(Identifier.parse(e.getAsString()));
		}
		return out;
	}

	private static JsonObject fixture(String name) throws IOException {
		return fixtures().stream().filter(c -> c.get("name").getAsString().equals(name)).findFirst().orElseThrow();
	}

	@Test
	void everyFixtureMatchesTheWorkbench() throws IOException {
		int count = 0;
		for (JsonObject c : fixtures()) {
			DustBill bill = DustPricing.price(design(shadesOf(c)), 1, vanilla, tolerance(c.get("tolerance").getAsDouble()));
			String name = c.get("name").getAsString();
			assertEquals(Set.copyOf(idsOf(c.getAsJsonArray("materials"))), bill.materials().keySet(), name);
			JsonArray picks = c.getAsJsonArray("picks");
			for (int s = 0; s < 8; s++) {
				JsonObject want = picks.get(s).getAsJsonObject();
				Map<Identifier, Double> got = bill.picks().get(s);
				assertEquals(want.size(), got.size(), name + " shade " + s);
				for (Map.Entry<String, JsonElement> e : want.entrySet()) {
					assertEquals(e.getValue().getAsDouble(), got.get(Identifier.parse(e.getKey())), 1e-6, name + " shade " + s + " " + e.getKey());
				}
			}
			count++;
		}
		assertTrue(count >= 15, "fixtures were loaded");
	}

	@Test
	void theToleranceSavesAMaterial() throws IOException {
		JsonObject c = fixture("tolerance saves a material");
		List<Integer> shades = shadesOf(c);
		DustBill with = DustPricing.price(design(shades), 1, vanilla, tolerance(0.01));
		DustBill without = DustPricing.price(design(shades), 1, vanilla, tolerance(0));
		assertEquals(Set.copyOf(idsOf(c.getAsJsonArray("without"))), without.materials().keySet());
		assertTrue(with.materials().size() < without.materials().size(), with.materials() + " vs " + without.materials());
	}

	@Test
	void anEarlierPickDecidesALaterShadesTie() throws IOException {
		DustBill forward = price(design(shadesOf(fixture("reuse order forward"))), 1);
		DustBill reversed = price(design(shadesOf(fixture("reuse order reversed"))), 1);
		assertNotEquals(forward.materials(), reversed.materials(), "the same colors in the other order price differently");
	}

	// ---- colors no mix reaches ---------------------------------------------------------------------------

	@Test
	void aVividColorNoMixReachesIsPricedAsItsNearestMix() {
		DustBill bill = price(design(flat(0xFFFF00FF)), 1);
		assertEquals(Map.of(id("amethyst"), 1), bill.materials());
		assertEquals(1, bill.base());
	}

	@Test
	void oneColorPerShadeModeStillPricesTheNearestPigment() throws IOException {
		DustTuning one = new DustTuning(1, 0.01, 1, 8, 1, DustTuning.DEFAULT.glowItem(), 1, DustTuning.DEFAULT.baseItem(), 1, 1);
		List<Integer> gold = palette("gold");
		double[] a = Oklab.fromArgb(gold.get(3));
		double[] b = Oklab.fromArgb(gold.get(5));
		int between = Oklab.toArgb(0.6, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2);
		DustBill bill = DustPricing.price(design(flat(between)), 1, vanilla, one);
		assertEquals(Map.of(id("gold"), 1), bill.materials());
	}

	@Test
	void pricingIsDeterministic() {
		DustDesign d = design(Arrays.asList(0xFF00FF40, 0xFFFF00FF, 0xFF112233, 0xFFFFFFFF, 0xFF000000, 0xFF808080, 0xFFFF8000, 0xFF0080FF));
		assertEquals(price(d, 3), price(d, 3));
	}

	// ---- count, style, glow, gem ------------------------------------------------------------------------

	@Test
	void theBillIsLinearInTheCountAndTheGemIsOncePerCraft() {
		DustDesign d = new DustDesign(Arrays.asList(0xFF00FF40, 0xFFFF00FF, 0xFF112233, 0xFFFFFFFF, 0xFF000000, 0xFF808080, 0xFFFF8000, 0xFF0080FF),
			Optional.of(style), true);
		DustBill one = price(d, 1);
		for (int count = 1; count <= 8; count++) {
			DustBill bill = price(d, count);
			final int n = count;
			assertEquals(one.materials().keySet(), bill.materials().keySet());
			one.materials().forEach((m, items) -> assertEquals(items * n, bill.materials().get(m), m + " x" + n));
			assertEquals(one.additive() * n, bill.additive());
			assertEquals(one.glowInk() * n, bill.glowInk());
			assertEquals(1, bill.base(), "the gem is once per craft");
			assertEquals(one.picks(), bill.picks());
		}
		assertThrows(IllegalArgumentException.class, () -> price(d, 0));
		assertThrows(IllegalArgumentException.class, () -> price(d, 9));
	}

	@Test
	void aStyleAddsItsAdditiveGlowAddsAnInkSacAndEveryCraftNeedsOneGem() throws IOException {
		List<Integer> gold = palette("gold");
		DustBill plain = price(new DustDesign(gold, Optional.empty(), false), 2);
		DustBill styled = price(new DustDesign(gold, Optional.of(style), false), 2);
		DustBill glowing = price(new DustDesign(gold, Optional.empty(), true), 2);
		DustBill both = price(new DustDesign(gold, Optional.of(style), true), 2);
		assertEquals(0, plain.additive());
		assertEquals(2, styled.additive());
		assertEquals(0, styled.glowInk());
		assertEquals(0, glowing.additive());
		assertEquals(2, glowing.glowInk());
		assertEquals(2, both.additive());
		assertEquals(2, both.glowInk());
		for (DustBill bill : List.of(plain, styled, glowing, both)) {
			assertEquals(1, bill.base());
			assertEquals(Map.of(id("gold"), 2), bill.materials());
		}
	}

	@Test
	void everyNumberComesFromTheTuning() throws IOException {
		DustTuning tuned = new DustTuning(2, 0.01, 3, 4, 3, id("ink_sac"), 5, Identifier.parse("t:gem"), 7, 1);
		DustDesign d = new DustDesign(palette("gold"), Optional.of(style), true);
		DustBill bill = DustPricing.price(d, 4, vanilla, tuned);
		assertEquals(Map.of(id("gold"), 2 * 4), bill.materials());
		assertEquals(3 * 4, bill.additive());
		assertEquals(5 * 4, bill.glowInk());
		assertEquals(7, bill.base(), "per craft, not per dust");
		assertThrows(IllegalArgumentException.class, () -> DustPricing.price(d, 5, vanilla, tuned));
	}

	// ---- validation --------------------------------------------------------------------------------------

	@Test
	void shadesMustBeOpaqueAndEight() {
		assertThrows(IllegalArgumentException.class, () -> design(flat(0x80FF0000)));
		assertThrows(IllegalArgumentException.class, () -> design(flat(0x00FF0000)));
		assertThrows(IllegalArgumentException.class, () -> design(List.of(0xFFFF0000)));
	}

	@Test
	void anEmptyPigmentTableCannotPrice() {
		assertThrows(IllegalStateException.class, () -> DustPricing.price(design(flat(0xFF123456)), 1, PigmentTable.EMPTY, DustTuning.DEFAULT));
	}
}
