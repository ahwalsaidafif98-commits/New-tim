package io.github.mackle449.trimsgalore.client.render.echoing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.SpecialPresets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** A blooming wearer's own texture: created once, repainted in place, closed only at the end of a tick. */
class EchoBloomTexturesTest {
	private static final class Store implements CustomTrimTextureCache.TextureStore {
		final Map<Identifier, int[]> live = new HashMap<>();
		int creates;
		int releases;

		@Override
		public void create(Identifier id, NativeImage image) {
			try (image) {
				int[] pixels = new int[image.getWidth() * image.getHeight()];
				for (int i = 0; i < pixels.length; i++) {
					pixels[i] = image.getPixel(i % image.getWidth(), i / image.getWidth());
				}
				assertEquals(null, live.put(id, pixels));
				creates++;
			}
		}

		@Override
		public void update(Identifier id, int[] pixels) {
			live.put(id, pixels.clone());
		}

		@Override
		public void release(Identifier id) {
			assertEquals(true, live.remove(id) != null);
			releases++;
		}
	}

	@Test
	void aBloomingWearersTextureIsRepaintedAndReleasedAtTheEndOfTheTick() {
		int[][] colors = new int[2][16 * 16];
		for (int f = 0; f < 2; f++) {
			for (int i = 0; i < colors[f].length; i++) {
				colors[f][i] = 0xFF000000 | ((i + f) % 8) * 0x202020;
			}
		}
		EchoingAnimation animation = EchoingAnimation.of(16, 16, colors, new int[] {0, 1}, new int[] {20, 20});
		int[] trim = new int[64 * 32];
		Arrays.fill(trim, 255);
		CustomTrimTextureCache.AlphaMask alpha = new CustomTrimTextureCache.AlphaMask(64, 32, trim);
		Identifier base = Identifier.withDefaultNamespace("trims/entity/humanoid/sentry");
		Store store = new Store();
		EchoBloomTextures textures = new EchoBloomTextures();
		List<EchoBlooms.Bloom> blooms = List.of(new EchoBlooms.Bloom(0, 1, false));
		EchoBlooms.Timing timing = EchoBlooms.Timing.DEFAULT;
		Identifier id = null;
		for (int i = 0; i < 200; i++) {
			double t = i * 0.25;
			int frame = animation.frameAt(t, 2);
			Identifier now = textures.texture(store, 7, base, SpecialPresets.OPAL, animation, alpha, frame, t, blooms, timing)
				.textureLocation();
			if (id != null) {
				assertEquals(id, now);
			}
			id = now;
			assertArrayEquals(EchoingShading.paintOverlay(trim, 64, 32, EchoingShading.shades(SpecialPresets.OPAL), animation, frame,
				(x, y) -> EchoBlooms.field(blooms, x, y, 64, 32, t, timing), timing.bloomShade()), store.live.get(id), "t=" + t);
		}
		assertEquals(1, store.creates);
		textures.prune(50, entity -> false);
		assertEquals(0, textures.size());
		assertEquals(0, store.releases, "pruning closes nothing");
		Identifier next = textures.texture(store, 7, base, SpecialPresets.OPAL, animation, alpha, 0, 50, blooms, timing).textureLocation();
		assertNotEquals(id, next, "a dropped id is not reused before the tick ends");
		textures.clear();
		assertEquals(0, store.releases, "a reload closes nothing either");
		textures.releaseRetired(store);
		assertEquals(2, store.releases);
		assertEquals(0, store.live.size());
	}
}
