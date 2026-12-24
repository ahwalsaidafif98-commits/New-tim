package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver.Weighted;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import org.junit.jupiter.api.Test;

class BlendPaletteResolverTest {
	private static ResourceKey<TrimMaterial> material(String path) {
		return ResourceKey.create(Registries.TRIM_MATERIAL, Identifier.fromNamespaceAndPath("test", path));
	}

	private static Identifier palette(String path) {
		return Identifier.fromNamespaceAndPath("test", "trim/" + path);
	}

	private static TrimPalette uniform(int argb) {
		int[] colors = new int[TrimPalette.SIZE];
		Arrays.fill(colors, argb);
		return TrimPalette.of(colors);
	}

	private static final ResourceKey<TrimMaterial> GOLD = material("gold");
	private static final ResourceKey<TrimMaterial> LAPIS = material("lapis");
	private static final ResourceKey<TrimMaterial> IRON = material("iron");
	private static final ResourceKey<TrimMaterial> REMOVED = material("removed");

	private static final TrimPalette BLACK = uniform(0xFF000000);
	private static final TrimPalette WHITE = uniform(0xFFFFFFFF);
	/** Eight distinct colors with mixed alpha, so index mixing or a lossy round trip would show. */
	private static final TrimPalette GOLD_COLORS = TrimPalette.of(
		0xFFFFF2A8, 0xFFF9DA4B, 0xFFE9B115, 0xCCC88A0F, 0x80A06A0A, 0xFF7A4E05, 0x01523303, 0x00000000);
	private static final TrimPalette GOLD_DARKER = uniform(0xFF806010);
	private static final TrimPalette LAPIS_COLORS = uniform(0xFF2040A0);
	private static final TrimPalette IRON_COLORS = uniform(0xFFC0C0C0);

	private static final Map<ResourceKey<TrimMaterial>, Identifier> MATERIAL_PALETTES =
		Map.of(GOLD, palette("gold"), LAPIS, palette("lapis"), IRON, palette("iron"));
	private static final Map<Identifier, TrimPalette> COLORS = Map.of(
		palette("gold"), GOLD_COLORS, palette("gold_darker"), GOLD_DARKER, palette("lapis"), LAPIS_COLORS,
		palette("iron"), IRON_COLORS);

	private static Optional<TrimPalette> resolve(DustComposition composition, List<EquipmentClientInfo.TrimOverride> overrides) {
		return BlendPaletteResolver.resolve(composition,
			key -> Optional.ofNullable(MATERIAL_PALETTES.get(key)), overrides, id -> Optional.ofNullable(COLORS.get(id)));
	}

	private static DustComposition composition(Map<ResourceKey<TrimMaterial>, Integer> weights) {
		return DustComposition.create(weights).getOrThrow();
	}

	private static EquipmentClientInfo.TrimOverride override(Optional<ResourceKey<TrimMaterial>> material,
		Optional<ResourceKey<TrimPattern>> pattern, Optional<Identifier> texture, Optional<Identifier> paletteId) {
		return new EquipmentClientInfo.TrimOverride(new EquipmentClientInfo.TrimPredicate(material, pattern), texture, paletteId);
	}

	/** Gold's darker variant, behind a pattern-specific gold override that must be ignored; iron swaps only its texture. */
	private static final List<EquipmentClientInfo.TrimOverride> GOLD_ASSET_OVERRIDES = List.of(
		override(Optional.of(GOLD), Optional.of(ResourceKey.create(Registries.TRIM_PATTERN, Identifier.withDefaultNamespace("sentry"))),
			Optional.empty(), Optional.of(palette("lapis"))),
		override(Optional.of(GOLD), Optional.empty(), Optional.empty(), Optional.of(palette("gold_darker"))),
		override(Optional.of(IRON), Optional.empty(), Optional.of(Identifier.withDefaultNamespace("iron_texture")), Optional.empty()));

	// ---- blend math ---------------------------------------------------------------------------------------

	@Test
	void oklabBlendMatchesHandComputedValues() {
		// 50% OKLab lightness of black/white is linear 0.125, sRGB 99 (0x63); 75% is linear 0.4219, sRGB 174 (0xAE).
		assertEquals(uniform(0xFF636363), BlendPaletteResolver.blend(List.of(new Weighted(BLACK, 420), new Weighted(WHITE, 420))));
		assertEquals(uniform(0xFFAEAEAE), BlendPaletteResolver.blend(List.of(new Weighted(BLACK, 210), new Weighted(WHITE, 630))));
		// Red + blue: values from an independent evaluation of Ottosson's formulas.
		assertEquals(uniform(0xFF8C53A2),
			BlendPaletteResolver.blend(List.of(new Weighted(uniform(0xFFFF0000), 420), new Weighted(uniform(0xFF0000FF), 420))));
		assertEquals(uniform(0xFF2E2E2E), BlendPaletteResolver.blend(List.of(new Weighted(uniform(0xFF808080), 420), new Weighted(BLACK, 420))));
		assertEquals(uniform(0xFF939393),
			BlendPaletteResolver.blend(List.of(new Weighted(uniform(0xFF404040), 280), new Weighted(uniform(0xFFC0C0C0), 560))));
	}

	@Test
	void fiftyFiftyGoldAndLapisMatchesIndependentValues() {
		TrimPalette expected = TrimPalette.of(0xFF889CAF, 0xFF869390, 0xFF818081, 0xE6736E77, 0xC0615E6E, 0xFF4F4F65, 0x803C405B, 0x8006133B);
		assertEquals(expected, BlendPaletteResolver.blend(List.of(new Weighted(GOLD_COLORS, 420), new Weighted(LAPIS_COLORS, 420))));
	}

	@Test
	void fiftyFiftyOfIdenticalPalettesIsExact() {
		assertEquals(GOLD_COLORS, BlendPaletteResolver.blend(List.of(new Weighted(GOLD_COLORS, 420), new Weighted(TrimPalette.of(
			0xFFFFF2A8, 0xFFF9DA4B, 0xFFE9B115, 0xCCC88A0F, 0x80A06A0A, 0xFF7A4E05, 0x01523303, 0x00000000), 420))));
	}

	@Test
	void oklabRoundTripIsWithinOnePerChannel() {
		// Vanilla palette PNGs are not copied into the tests; a dense sRGB grid (steps of 5, plus the extremes and
		// every gray) covers any palette color.
		for (int r = 0; r < 256; r += 5) {
			for (int g = 0; g < 256; g += 5) {
				for (int b = 0; b < 256; b += 5) {
					assertRoundTrip(r, g, b);
				}
			}
		}
		for (int v = 0; v < 256; v++) {
			assertRoundTrip(v, v, v);
		}
		for (int c : GOLD_COLORS.colors()) {
			assertRoundTrip((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF);
		}
	}

	private static void assertRoundTrip(int r, int g, int b) {
		double[] lab = BlendPaletteResolver.linearToOklab(
			BlendPaletteResolver.srgbToLinear(r), BlendPaletteResolver.srgbToLinear(g), BlendPaletteResolver.srgbToLinear(b));
		double[] back = BlendPaletteResolver.oklabToLinear(lab[0], lab[1], lab[2]);
		String at = r + "," + g + "," + b;
		assertTrue(Math.abs(r - BlendPaletteResolver.linearToSrgb(back[0])) <= 1, at);
		assertTrue(Math.abs(g - BlendPaletteResolver.linearToSrgb(back[1])) <= 1, at);
		assertTrue(Math.abs(b - BlendPaletteResolver.linearToSrgb(back[2])) <= 1, at);
	}

	@Test
	void alphaIsAveragedLinearly() {
		// (0 + 255) / 2 = 127.5, rounded half up; RGB of white over transparent black still blends in OKLab.
		assertEquals(uniform(0x80636363), BlendPaletteResolver.blend(List.of(new Weighted(uniform(0x00000000), 420), new Weighted(WHITE, 420))));
		assertEquals(uniform(0x40FFFFFF), BlendPaletteResolver.blend(List.of(new Weighted(uniform(0x00FFFFFF), 630), new Weighted(WHITE, 210))));
	}

	@Test
	void blendIsPerIndex() {
		TrimPalette ramp = TrimPalette.of(0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF);
		TrimPalette blended = BlendPaletteResolver.blend(List.of(new Weighted(ramp, 420), new Weighted(BLACK, 420)));
		assertEquals(TrimPalette.of(0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF636363, 0xFF636363, 0xFF636363, 0xFF636363), blended);
	}

	@Test
	void srgbRoundTripIsLossless() {
		for (int i = 0; i < 256; i++) {
			assertEquals(i, BlendPaletteResolver.linearToSrgb(BlendPaletteResolver.srgbToLinear(i)), "value " + i);
		}
	}

	// ---- single material is exact -------------------------------------------------------------------------

	@Test
	void singleMaterialIsExact() {
		assertSame(GOLD_COLORS, BlendPaletteResolver.blend(List.of(new Weighted(GOLD_COLORS, DustComposition.TOTAL))));
		assertEquals(Optional.of(GOLD_COLORS), resolve(DustComposition.of(GOLD), List.of()));
		// The same palette at several weights is still that palette (e.g. two materials sharing one palette).
		assertSame(GOLD_COLORS, BlendPaletteResolver.blend(List.of(new Weighted(GOLD_COLORS, 280), new Weighted(GOLD_COLORS, 560))));
	}

	// ---- override selection -------------------------------------------------------------------------------

	@Test
	void materialOnlyOverrideSelectsItsPalette() {
		assertEquals(palette("gold_darker"), BlendPaletteResolver.paletteFor(GOLD, palette("gold"), GOLD_ASSET_OVERRIDES));
		assertEquals(Optional.of(GOLD_DARKER), resolve(DustComposition.of(GOLD), GOLD_ASSET_OVERRIDES));
	}

	@Test
	void materialsWithoutOverrideKeepTheirPalette() {
		assertEquals(palette("lapis"), BlendPaletteResolver.paletteFor(LAPIS, palette("lapis"), GOLD_ASSET_OVERRIDES));
		// A texture-only override is ignored: the material keeps its palette.
		assertEquals(palette("iron"), BlendPaletteResolver.paletteFor(IRON, palette("iron"), GOLD_ASSET_OVERRIDES));
		assertEquals(palette("gold"), BlendPaletteResolver.paletteFor(GOLD, palette("gold"), List.of()));
	}

	@Test
	void overridesApplyPerMaterialInABlend() {
		DustComposition mix = composition(Map.of(GOLD, 420, LAPIS, 420));
		TrimPalette onGoldArmor = resolve(mix, GOLD_ASSET_OVERRIDES).orElseThrow();
		assertEquals(BlendPaletteResolver.blend(List.of(new Weighted(GOLD_DARKER, 420), new Weighted(LAPIS_COLORS, 420))), onGoldArmor);
		TrimPalette elsewhere = resolve(mix, List.of()).orElseThrow();
		assertEquals(BlendPaletteResolver.blend(List.of(new Weighted(GOLD_COLORS, 420), new Weighted(LAPIS_COLORS, 420))), elsewhere);
		assertTrue(!onGoldArmor.equals(elsewhere));
	}

	/** A design's material {@code Ref}: darker only on the asset that overrides that material, as vanilla's patterns. */
	@Test
	void aRefPaletteTakesItsMaterialsOverrideOnThatAsset() {
		assertEquals(palette("gold_darker"), refPaletteId("gold", GOLD_ASSET_OVERRIDES));
		assertEquals(palette("lapis"), refPaletteId("lapis", GOLD_ASSET_OVERRIDES), "another material on that armor");
		assertEquals(palette("iron"), refPaletteId("iron", GOLD_ASSET_OVERRIDES), "a texture-only override keeps the palette");
		assertEquals(palette("gold"), refPaletteId("gold", List.of()), "armor without overrides (chainmail)");
		assertEquals(palette("unknown"), refPaletteId("unknown", GOLD_ASSET_OVERRIDES), "no material has this palette");
	}

	private static Identifier refPaletteId(String path, List<EquipmentClientInfo.TrimOverride> overrides) {
		return BlendPaletteResolver.refPaletteId(palette(path), overrides, key -> Optional.ofNullable(MATERIAL_PALETTES.get(key)));
	}

	// ---- missing keys -------------------------------------------------------------------------------------

	@Test
	void missingKeysAreSkippedAndTheRestRenormalized() {
		assertEquals(Optional.of(GOLD_COLORS), resolve(composition(Map.of(GOLD, 420, REMOVED, 420)), List.of()));
		// A material whose palette PNG is missing is skipped the same way.
		Optional<TrimPalette> noLapisPng = BlendPaletteResolver.resolve(composition(Map.of(GOLD, 280, LAPIS, 560)),
			key -> Optional.ofNullable(MATERIAL_PALETTES.get(key)), List.of(),
			id -> id.equals(palette("lapis")) ? Optional.empty() : Optional.ofNullable(COLORS.get(id)));
		assertEquals(Optional.of(GOLD_COLORS), noLapisPng);
	}

	@Test
	void allMissingIsEmpty() {
		assertEquals(Optional.empty(), resolve(DustComposition.of(REMOVED), List.of()));
		assertEquals(Optional.empty(), BlendPaletteResolver.resolve(composition(Map.of(GOLD, 420, LAPIS, 420)),
			key -> Optional.ofNullable(MATERIAL_PALETTES.get(key)), List.of(), id -> Optional.empty()));
	}
}
