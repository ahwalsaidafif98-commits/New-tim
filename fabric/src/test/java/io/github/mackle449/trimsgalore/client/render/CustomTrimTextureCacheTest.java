package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.render.design.DesignTextureCache;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingMask;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingParams;
import io.github.mackle449.trimsgalore.trim.Cells;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.Test;

/** The texture cache over a fake store (no GL context): overlay textures, deferred release and retried builds. */
class CustomTrimTextureCacheTest {
	/** One 64x32 texture. */
	private static final long FRAME_BYTES = 64 * 32 * 4;
	private static final ResourceManager NO_RESOURCES = ResourceManager.Empty.INSTANCE;

	/** A generated (design) base: needs no resources. */
	private static Identifier base() {
		Cells cells = Cells.empty();
		for (int x = 0; x < Cells.WIDTH; x++) {
			for (int y = 0; y < 8; y++) {
				cells = cells.with(x, y, Cells.DRAWN);
			}
		}
		return DesignTextureCache.shared().base(cells, 0);
	}

	private static CustomTrimTextureCache.OverlayKey twinkle(Identifier base, int sparkleTicks, long step) {
		return new CustomTrimTextureCache.OverlayKey(base, new TwinklingMask(TwinklingParams.of(8, sparkleTicks)), step);
	}

	@Test
	void twinklingStepsShareOneTextureAndLookLikeFreshBuilds() {
		FakeTextureStore store = new FakeTextureStore();
		CustomTrimTextureCache cache = new CustomTrimTextureCache(store, CustomTrimTextureCache.DEFAULT_MAX_BYTES, () -> 0);
		Identifier base = base();
		Identifier texture = cache.getOrBuild(NO_RESOURCES, twinkle(base, 8, 0)).orElseThrow().textureLocation();
		for (int step = 1; step < 1200; step++) { // 600 ticks, each step asked for by two wearers
			for (int wearer = 0; wearer < 2; wearer++) {
				assertEquals(texture, cache.getOrBuild(NO_RESOURCES, twinkle(base, 8, step)).orElseThrow().textureLocation());
			}
			cache.releaseRetired();
		}
		assertEquals(1, cache.textureBuilds(), "texture builds over 1200 steps");
		assertEquals(1, store.creates);
		assertEquals(1199, store.updates, "one in-place repaint per new step, none for a repeated one");
		assertEquals(0, store.releases);
		assertEquals(1, cache.size());
		assertEquals(FRAME_BYTES, cache.bytes());

		// The repainted texture holds exactly what a texture built for that step would.
		for (long step : new long[] {1199, 3, 700}) {
			cache.getOrBuild(NO_RESOURCES, twinkle(base, 8, step));
			FakeTextureStore fresh = new FakeTextureStore();
			Identifier built = new CustomTrimTextureCache(fresh, FRAME_BYTES, () -> 0)
				.getOrBuild(NO_RESOURCES, twinkle(base, 8, step)).orElseThrow().textureLocation();
			assertArrayEquals(fresh.live.get(built), store.live.get(texture), "step " + step);
		}
		// Another mask is another texture.
		assertNotEquals(texture, cache.getOrBuild(NO_RESOURCES, twinkle(base, 9, 0)).orElseThrow().textureLocation());
		assertEquals(2, cache.textureBuilds());
	}

	@Test
	void releaseWaitsForTheEndOfTheFrameAndTheIdWithIt() {
		FakeTextureStore store = new FakeTextureStore();
		CustomTrimTextureCache cache = new CustomTrimTextureCache(store, FRAME_BYTES, () -> 0); // room for one texture
		Identifier base = base();
		Identifier first = cache.getOrBuild(NO_RESOURCES, twinkle(base, 8, 0)).orElseThrow().textureLocation();
		Identifier second = cache.getOrBuild(NO_RESOURCES, twinkle(base, 9, 0)).orElseThrow().textureLocation(); // evicts first
		Identifier third = cache.getOrBuild(NO_RESOURCES, twinkle(base, 10, 0)).orElseThrow().textureLocation();
		assertEquals(0, store.releases, "nothing closes inside the frame");
		assertTrue(store.live.containsKey(first), "an evicted texture can still be drawn this frame");
		assertNotEquals(first, second);
		assertNotEquals(first, third, "a retired id is not reused within the frame");
		assertNotEquals(second, third);
		cache.clear();
		assertEquals(0, store.releases, "clear defers too");
		assertEquals(3, cache.liveTextureIds());

		cache.releaseRetired();
		assertEquals(3, store.releases);
		assertTrue(store.live.isEmpty());
		assertEquals(0, cache.liveTextureIds());
		assertEquals(first, cache.getOrBuild(NO_RESOURCES, twinkle(base, 8, 0)).orElseThrow().textureLocation(),
			"free again after the frame");
	}

	@Test
	void aFailedBuildIsRetriedLater() {
		FakeTextureStore store = new FakeTextureStore();
		long[] now = {0};
		CustomTrimTextureCache cache = new CustomTrimTextureCache(store, FRAME_BYTES * 4, () -> now[0]);
		Identifier base = base();
		store.failing = true;
		assertTrue(cache.getOrBuild(NO_RESOURCES, twinkle(base, 8, 0)).isEmpty());
		assertEquals(0, cache.liveTextureIds(), "a failed build keeps no id");
		store.failing = false;
		now[0] = LruCache.RETRY_NANOS - 1;
		assertTrue(cache.getOrBuild(NO_RESOURCES, twinkle(base, 8, 1)).isEmpty(), "not retried every call");
		now[0] = LruCache.RETRY_NANOS;
		assertTrue(cache.getOrBuild(NO_RESOURCES, twinkle(base, 8, 2)).isPresent());
		assertEquals(1, cache.textureBuilds());
	}

	@Test
	void aMissingBaseIsRetriedNotRememberedForEver() {
		FakeTextureStore store = new FakeTextureStore();
		long[] now = {0};
		CustomTrimTextureCache cache = new CustomTrimTextureCache(store, FRAME_BYTES * 4, () -> now[0]);
		Identifier gone = Identifier.fromNamespaceAndPath("trimsgalore", "design/not_generated");
		assertTrue(cache.trimAlpha(NO_RESOURCES, gone).isEmpty());
		assertTrue(cache.getOrBuild(NO_RESOURCES, twinkle(gone, 8, 0)).isEmpty());
		now[0] = LruCache.RETRY_NANOS;
		assertTrue(cache.getOrBuild(NO_RESOURCES, twinkle(base(), 8, 0)).isPresent());
		assertEquals(1, cache.textureBuilds());
	}
}
