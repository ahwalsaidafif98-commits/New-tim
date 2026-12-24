package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.render.echoing.EchoingAnimation;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingShading;
import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
import io.github.mackle449.trimsgalore.client.render.lava.LavaShading;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.io.IOException;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Which pixels the Magmatic and Echoing masks of the shader-pack pass select (Twinkling's is its overlay frame). */
class ShaderGlowMaskTest {
	private static final TrimPalette PALETTE = TrimPalette.of(
		0xFFD8E6FF, 0xFFA8C4F2, 0xFF7BA0E0, 0xFF557FC8, 0xFF3A62AA, 0xFF284A8C, 0xFF1B336B, 0xFF10204A);

	@Test
	void magmaticGlowsEverywhereAndFullyOnTheHotSpots() {
		// Source values 0, 0.1 (still cold), 0.325 (half hot), 0.55 and 1 (hot); the last pixel is not trim.
		float[][] luma = {{0f, 0.1f, 0.325f, 0.55f, 1f, 1f}};
		LavaAnimation animation = new LavaAnimation(6, 1, luma, new int[] {0}, new int[] {1});
		int[] base = {0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0};
		int[] frame = LavaShading.recolor(base, 6, 1, PALETTE, LavaShading.Range.MAGMATIC, animation, 0);
		int[] hot = LavaShading.hotSpots(frame, 6, 1, animation, 0);
		assertEquals(Math.round(LavaShading.COLD_GLOW * 255), hot[0] >>> 24, "cold pixels still glow");
		assertEquals(frame[0] & 0xFFFFFF, hot[0] & 0xFFFFFF);
		assertEquals(Math.round(LavaShading.COLD_GLOW * 255), hot[1] >>> 24);
		assertEquals(Math.round((LavaShading.COLD_GLOW + (1 - LavaShading.COLD_GLOW) * 0.5f) * 255), hot[2] >>> 24, 1);
		assertEquals(frame[2] & 0xFFFFFF, hot[2] & 0xFFFFFF, "the frame's own color");
		assertEquals(frame[3], hot[3]);
		assertEquals(frame[4], hot[4]);
		assertEquals(0, hot[5], "never outside the trim");
	}

	@Test
	void theHotSpotMaskIsOneTextureRepaintedWithTheFrame() throws IOException {
		float[][] luma = {{0f, 1f}, {1f, 0f}};
		LavaAnimation animation = new LavaAnimation(2, 1, luma, new int[] {0, 1}, new int[] {4, 4});
		FakeTextureStore store = new FakeTextureStore();
		CustomTrimTextureCache cache = new CustomTrimTextureCache(store, CustomTrimTextureCache.DEFAULT_MAX_BYTES, () -> 0);
		VanillaResources resources = new VanillaResources();
		Identifier base = Identifier.withDefaultNamespace("trims/entity/humanoid/sentry");
		for (int frame = 0; frame < animation.frameCount(); frame++) {
			cache.getOrBuild(resources, new CustomTrimTextureCache.LavaGlowKey(new CustomTrimTextureCache.LavaKey(base, PALETTE,
				LavaShading.Range.MAGMATIC, animation, frame))).orElseThrow();
		}
		assertEquals(1, store.creates);
		assertEquals(animation.frameCount() - 1, store.updates);
	}

	@Test
	void echoingKeepsOnlyBloomPixelsAtTheBloomStrength() {
		int[][] colors = {{0xFF051D25, 0xFF0A2A33, 0xFF5CD6CF, 0xFFC8FFF6}};
		EchoingAnimation animation = EchoingAnimation.of(4, 1, colors, new int[] {0}, new int[] {1});
		EchoingShading.Shades shades = EchoingShading.shades(PALETTE);
		int[] trim = {255, 255, 255, 0};
		double[] bloom = {0, 0.4, 1, 1};
		int[] glow = EchoingShading.paintBloomGlow(trim, 4, 1, shades, animation, 0, (x, y) -> bloom[x], -1);
		assertEquals(0, glow[0], "no bloom, no pass (specks stay out)");
		assertEquals(Math.round(0.4 * 255), glow[1] >>> 24);
		assertEquals(EchoingShading.bloomColor(shades, animation.index(0, 1, 0), 0.4) & 0xFFFFFF, glow[1] & 0xFFFFFF);
		assertEquals(255, glow[2] >>> 24);
		assertEquals(shades.hot() & 0xFFFFFF, glow[2] & 0xFFFFFF);
		assertEquals(0, glow[3], "never outside the trim");
		assertTrue(java.util.Arrays.stream(EchoingShading.paintBloomGlow(trim, 4, 1, shades, animation, 0, (x, y) -> 0, -1))
			.allMatch(p -> p == 0));
	}
}
