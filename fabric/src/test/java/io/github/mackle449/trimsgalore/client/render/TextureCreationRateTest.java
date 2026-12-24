package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Steady animation creates no textures: per style, and with every style on screen at once, a texture is made the first
 * time a stream is drawn and only repainted after that. Prints creations per second (60 fps); before the 2026-11 perf
 * pass the same run created about 415/s, then 357/s, with every style on screen.
 */
class TextureCreationRateTest {
	private static final int WINDOW_TICKS = 600;
	private static final int FRAMES_PER_TICK = 3;

	@Test
	void everyStreamCreatesOneTextureAndNoneAfterThat() throws IOException {
		VanillaResources resources = new VanillaResources();
		List<TrimStyleScenarios.Scenario> all = new TrimStyleScenarios().all(new LegacyTrimFrames(new VanillaResources()));
		// Two players' worth of worn sheets: each style's streams over the humanoid and leggings sheets.
		Map<String, List<TrimStyleScenarios.Scenario>> byStyle = new LinkedHashMap<>();
		List<TrimStyleScenarios.Scenario> everything = new ArrayList<>();
		for (TrimStyleScenarios.Scenario scenario : all) {
			if (scenario.style().startsWith("static") || !scenario.base().name().startsWith("sentry")) {
				continue;
			}
			byStyle.computeIfAbsent(scenario.style(), s -> new ArrayList<>()).add(scenario);
			everything.add(scenario);
		}
		byStyle.put("ALL " + everything.size() + " streams", everything);
		for (Map.Entry<String, List<TrimStyleScenarios.Scenario>> style : byStyle.entrySet()) {
			FakeTextureStore store = new FakeTextureStore();
			CustomTrimTextureCache cache = new CustomTrimTextureCache(store, CustomTrimTextureCache.DEFAULT_MAX_BYTES, () -> 0);
			long[] builds = new long[2];
			// The all-at-once run is the heaviest; a tenth of the window is plenty to show it settles.
			int ticks = style.getValue() == everything ? WINDOW_TICKS / 2 : WINDOW_TICKS;
			long start = System.nanoTime();
			for (int window = 0; window < 2; window++) {
				long before = cache.textureBuilds();
				for (int frame = window * ticks * FRAMES_PER_TICK; frame < (window + 1) * ticks * FRAMES_PER_TICK; frame++) {
					for (TrimStyleScenarios.Scenario scenario : style.getValue()) {
						cache.getOrBuild(resources, scenario.ask().key(frame / (double) FRAMES_PER_TICK)).orElseThrow();
					}
					if (frame % FRAMES_PER_TICK == 0) {
						cache.releaseRetired();
					}
				}
				builds[window] = cache.textureBuilds() - before;
			}
			double seconds = ticks / 20.0;
			System.out.printf("[CreationRate] %s (%d streams): first %.0f s %.2f/s, next %.0f s %.2f/s, %.0f repaints/s, %.1f ms CPU per game second%n",
				style.getKey(), style.getValue().size(), seconds, builds[0] / seconds, seconds, builds[1] / seconds,
				cache.textureRepaints() / (2 * seconds), (System.nanoTime() - start) / 1e6 / (2 * seconds));
			assertEquals(style.getValue().size(), builds[0], style.getKey() + ": one texture per stream");
			assertEquals(0, builds[1], style.getKey() + ": steady animation creates nothing");
			assertEquals(style.getValue().size(), store.creates, style.getKey());
			assertEquals(0, store.releases, style.getKey());
		}
		// Each base texture and base palette was read once per cache, however many frames used it.
		resources.opens.forEach((file, opens) -> assertEquals(true, opens <= byStyle.size(), file + " read " + opens + " times"));
	}
}
