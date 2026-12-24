package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Releases wait for the end of the tick, failures are remembered per base, and the memos answer what they stand for. */
class TextureLifecycleTest {
	private static final long SHEET_BYTES = 64 * 32 * 4;

	@Test
	void everyStylesReleaseWaitsForTheEndOfTheTick() throws IOException {
		VanillaResources resources = new VanillaResources();
		List<TrimStyleScenarios.Scenario> scenarios = new TrimStyleScenarios().all(new LegacyTrimFrames(new VanillaResources()));
		FakeTextureStore store = new FakeTextureStore();
		// Room for three sheets: nearly every request evicts a stream.
		CustomTrimTextureCache cache = new CustomTrimTextureCache(store, SHEET_BYTES * 3, () -> 0);
		for (int tick = 0; tick < 3; tick++) {
			int released = store.releases;
			for (TrimStyleScenarios.Scenario scenario : scenarios) {
				cache.getOrBuild(resources, scenario.ask().key(tick * 1.5)).orElseThrow();
				cache.getOrBuild(resources, scenario.ask().key(tick * 1.5 + 7)).orElseThrow();
			}
			assertEquals(released, store.releases, "nothing closes inside a tick");
			assertEquals(store.live.size(), cache.liveTextureIds(), "retired ids stay taken");
			cache.releaseRetired();
			assertEquals(cache.size(), store.live.size(), "the tick's end closes what was evicted");
		}
		int released = store.releases;
		cache.clear();
		assertEquals(released, store.releases, "a reload defers too");
		cache.releaseRetired();
		assertTrue(store.live.isEmpty());
		assertEquals(store.creates, store.releases);
		assertEquals(0, cache.liveTextureIds());
	}

	@Test
	void aMissingBaseLogsOnceWhateverAsksForIt() throws IOException {
		VanillaResources resources = new VanillaResources();
		List<TrimStyleScenarios.Scenario> scenarios = new TrimStyleScenarios().all(new LegacyTrimFrames(new VanillaResources()));
		long[] now = {0};
		CustomTrimTextureCache cache = new CustomTrimTextureCache(new FakeTextureStore(), CustomTrimTextureCache.DEFAULT_MAX_BYTES,
			() -> now[0]);
		Identifier gone = Identifier.fromNamespaceAndPath("trimsgalore", "design/not_generated");
		TrimStyleScenarios scenariosSource = new TrimStyleScenarios();
		for (int step = 0; step < 400; step++) {
			now[0] = step * LruCache.RETRY_NANOS / 20; // 20 retry periods
			assertTrue(cache.getOrBuild(resources, new CustomTrimTextureCache.SlimeKey(gone, SpecialPresets.RAINBOW8,
				new StyleEffect.Slime(), step % 40, CustomTrimTextureCache.Kind.TRIM)).isEmpty());
			assertTrue(cache.getOrBuild(resources, new CustomTrimTextureCache.LavaKey(gone, scenariosSource.gold,
				io.github.mackle449.trimsgalore.client.render.lava.LavaShading.Range.FULL, scenariosSource.flow, step)).isEmpty());
			assertTrue(cache.trimAlpha(resources, gone).isEmpty());
		}
		assertEquals(1, cache.failureLogs(), "one log line for one broken base");
		assertTrue(cache.getOrBuild(resources, scenarios.get(0).ask().key(0)).isPresent(), "other bases still build");
		assertEquals(1, cache.failureLogs());
		assertEquals(1, cache.liveTextureIds(), "failed builds keep no id");
	}

	@Test
	void pulsePalettesAreComputedOncePerStepAndMatchTheDirectMath() throws IOException {
		TrimStyleScenarios source = new TrimStyleScenarios();
		PulsePalettes.clear();
		StyleEffect.Pulsing slide = new StyleEffect.Pulsing(40, 7f);
		StyleEffect.Pulsing loop = new StyleEffect.Pulsing(33, 5f, true, false);
		StyleEffect.Pulsing special = SpecialPresets.specialPulsing(new StyleEffect.Pulsing(40, 7f));
		for (StyleEffect.Pulsing effect : new StyleEffect.Pulsing[] {slide, loop, special}) {
			TrimPalette palette = effect == special ? SpecialPresets.SPECIAL_PULSING : source.gold;
			for (int i = 0; i < 4000; i++) {
				double t = i * 0.173 + (i % 3 == 0 ? 100_000 : 0);
				assertEquals(LegacyTrimFrames.pulsePalette(effect, palette, t, source.rainbow),
					PulsePalettes.at(effect, palette, t, () -> source.rainbow), "t=" + t);
			}
		}
		long computed = PulsePalettes.computed();
		for (int frame = 0; frame < 640 * 6; frame++) { // special Pulsing's whole loop, three frames per half tick, six wearers
			PulsePalettes.at(special, SpecialPresets.SPECIAL_PULSING, (frame % 640) * 0.5, () -> source.rainbow);
		}
		assertTrue(PulsePalettes.computed() - computed <= 640, "at most one computation per step of a loop");
		computed = PulsePalettes.computed();
		for (int frame = 0; frame < 640; frame++) {
			PulsePalettes.at(special, SpecialPresets.SPECIAL_PULSING, frame * 0.5, () -> source.rainbow);
		}
		assertEquals(computed, PulsePalettes.computed(), "a repeated loop computes nothing");
		assertTrue(PulsePalettes.size() <= PulsePalettes.MAX_ENTRIES);
	}

	@Test
	void effectiveEffectsAreRememberedAndUnchanged() {
		assertEquals(LegacyTrimFrames.specialPulsing(new StyleEffect.Pulsing(40, 5f)),
			SpecialPresets.specialPulsing(new StyleEffect.Pulsing(40, 5f)));
		StyleParams params = new StyleParams(Map.of("period_ticks", new StyleParams.Value.Num(90)));
		StyleSettings.clearCache();
		for (StyleEffect own : new StyleEffect[] {new StyleEffect.Pulsing(40, 7f), new StyleEffect.Slime(), new StyleEffect.Twinkling(),
			new StyleEffect.Magmatic(), new StyleEffect.EndPortal()}) {
			var style = TrimStyles.holder(own, true);
			for (Optional<StyleParams> p : List.<Optional<StyleParams>>of(Optional.empty(), Optional.of(params))) {
				StyleEffect plain = StyleSettings.effect(new PaletteSource.Colors(SpecialPresets.OPAL), Optional.of(style), p).orElseThrow();
				StyleEffect special = StyleSettings.effect(new PaletteSource.None(), Optional.of(style), p).orElseThrow();
				assertEquals(StyleSettings.apply(own, p), plain);
				assertEquals(StyleSettings.apply(SpecialPresets.presetSettings(own), p), special);
				assertSame(plain, StyleSettings.effect(new PaletteSource.Colors(SpecialPresets.OPAL), Optional.of(style), p).orElseThrow());
				assertSame(special, StyleSettings.effect(new PaletteSource.None(), Optional.of(style), p).orElseThrow());
				assertSame(plain, StyleSettings.effect(Optional.of(style), p).orElseThrow());
			}
		}
		var pulsing = TrimStyles.holder(new StyleEffect.Pulsing(40, 7f), true);
		StyleEffect before = StyleSettings.effect(new PaletteSource.None(), Optional.of(pulsing), Optional.empty()).orElseThrow();
		for (int i = 0; i < StyleSettings.MAX_PLANS * 2; i++) { // new params instances, as new components bring
			StyleSettings.effect(Optional.of(pulsing),
				Optional.of(new StyleParams(Map.of("period_ticks", new StyleParams.Value.Num(i + 4)))));
		}
		assertNotSame(before, StyleSettings.effect(new PaletteSource.None(), Optional.of(pulsing), Optional.empty()).orElseThrow(),
			"the memo is bounded");
		StyleSettings.clearCache();
	}

	@Test
	void pulsingTrimsAskForOneStreamAndOthersForThePlainKey() {
		Identifier base = Identifier.withDefaultNamespace("trims/entity/humanoid/sentry");
		PaletteSource colors = new PaletteSource.Colors(SpecialPresets.OPAL);
		try {
			StyleRenderer.overrideClock(3.0);
			var pulsing = Optional.of(TrimStyles.holder(new StyleEffect.Pulsing(40, 7f), false));
			var first = (CustomTrimTextureCache.PulseKey) StyleRenderer.paletteKey(base, pulsing, Optional.empty(), colors,
				SpecialPresets.OPAL, CustomTrimTextureCache.Kind.TRIM);
			assertEquals(StyleRenderer.pulsedPalette(pulsing, colors, SpecialPresets.OPAL), first.palette());
			StyleRenderer.overrideClock(13.0);
			var later = (CustomTrimTextureCache.PulseKey) StyleRenderer.paletteKey(base, pulsing, Optional.empty(), colors,
				SpecialPresets.OPAL, CustomTrimTextureCache.Kind.TRIM);
			assertTrue(!first.palette().equals(later.palette()));
			assertEquals(first.stream(), later.stream());
			var plain = StyleRenderer.paletteKey(base, Optional.empty(), Optional.empty(), colors, SpecialPresets.OPAL,
				CustomTrimTextureCache.Kind.TRIM);
			assertEquals(new CustomTrimTextureCache.Key(base, SpecialPresets.OPAL), plain);
		} finally {
			StyleRenderer.overrideClock(null);
		}
	}

	@Test
	void aTrimShapeSaysWhichTexelsDrawAndWhetherAnyIsTranslucent() {
		int[] opaque = {0, 0xFF000000, 0x00123456, 0xFFFFFFFF};
		TrimShape shape = TrimShape.of(2, 2, opaque);
		assertTrue(shape.transparent().get(0) && !shape.transparent().get(1) && shape.transparent().get(2));
		assertTrue(!shape.translucent());
		assertEquals(shape, TrimShape.of(2, 2, new int[] {0, 0xFF111111, 0, 0xFF222222}), "same shape, other colors");
		assertTrue(TrimShape.of(2, 2, new int[] {0, 0x80000000, 0, 0xFFFFFFFF}).translucent());
	}

	@Test
	void cellsKeepTheirContentHash() {
		Cells cells = Cells.empty().with(3, 4, Cells.DRAWN);
		assertEquals(Arrays.hashCode(cells.toPacked()), cells.hashCode());
		assertEquals(cells.hashCode(), cells.hashCode());
		assertEquals(cells.hashCode(), Cells.ofPacked(cells.toPacked()).hashCode());
		assertEquals(Arrays.hashCode(Cells.empty().toPacked()), Cells.empty().hashCode());
		assertArrayEquals(cells.toPacked(), Cells.ofPacked(cells.toPacked()).toPacked());
	}
}
