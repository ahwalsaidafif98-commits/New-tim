package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * "Visually identical": for every style (standard, variants, special presets) on worn sheets, icons and a drawn design,
 * the texture the cache holds at a moment has exactly the pixels the pre-perf-pass builders ({@link LegacyTrimFrames})
 * produced for that moment, whether the texture was just created or repainted in place from any earlier step.
 */
class TrimFrameIdentityTest {
	/** Client times (ticks): a dense run, loop wraps, fractions, large clocks, and jumps backwards. */
	private static List<Double> times() {
		List<Double> out = new ArrayList<>();
		for (double t = 0; t < 12; t += 0.25) {
			out.add(t);
		}
		for (double t : new double[] {19.9, 20, 39.75, 40, 59.5, 60, 79.5, 80.25, 111, 159.5, 160, 319.5, 320, 320.5, 641.25,
			12345.75, 80, 3.5, 1_000_000.25, 0}) {
			out.add(t);
		}
		return out;
	}

	@Test
	void repaintedAndFreshTexturesMatchTheOldBuildersPixelForPixel() throws IOException {
		VanillaResources resources = new VanillaResources();
		LegacyTrimFrames legacy = new LegacyTrimFrames(new VanillaResources());
		List<TrimStyleScenarios.Scenario> scenarios = new TrimStyleScenarios().all(legacy);
		FakeTextureStore store = new FakeTextureStore();
		CustomTrimTextureCache cache = new CustomTrimTextureCache(store, CustomTrimTextureCache.DEFAULT_MAX_BYTES, () -> 0);
		long compared = 0;
		long visible = 0;
		List<Double> times = times();
		for (double time : times) {
			for (TrimStyleScenarios.Scenario scenario : scenarios) {
				Identifier texture = cache.getOrBuild(resources, scenario.ask().key(time))
					.orElseThrow(() -> new AssertionError("no texture: " + scenario.name())).textureLocation();
				LegacyTrimFrames.Pixels expected = scenario.legacy().pixels(time);
				assertArrayEquals(expected.argb(), store.live.get(texture), scenario.name() + " at t=" + time);
				compared++;
				for (int argb : expected.argb()) {
					if (argb >>> 24 != 0) {
						visible++;
						break;
					}
				}
			}
			cache.releaseRetired();
		}
		// Fresh textures (the create path) at a few of those times.
		for (double time : new double[] {7.25, 80.25, 12345.75}) {
			FakeTextureStore freshStore = new FakeTextureStore();
			CustomTrimTextureCache fresh = new CustomTrimTextureCache(freshStore, CustomTrimTextureCache.DEFAULT_MAX_BYTES, () -> 0);
			for (TrimStyleScenarios.Scenario scenario : scenarios) {
				Identifier texture = fresh.getOrBuild(resources, scenario.ask().key(time)).orElseThrow().textureLocation();
				assertArrayEquals(scenario.legacy().pixels(time).argb(), freshStore.live.get(texture),
					"fresh " + scenario.name() + " at t=" + time);
				compared++;
				fresh.releaseRetired();
			}
		}
		System.out.println("[TrimFrameIdentity] " + scenarios.size() + " streams, " + compared + " frames compared, "
			+ visible + " non-blank, builds " + cache.textureBuilds());
		assertTrue(visible > compared / 2, "the comparison is not vacuous: " + visible + " of " + compared);
	}
}
