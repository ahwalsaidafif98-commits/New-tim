package io.github.mackle449.trimsgalore.client.render.voided;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.render.IrisCompat;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** Voided under a shader pack: which draws take the projected route, where it samples, and the offscreen star pass's math. */
class VoidedProjectedTest {
	@Test
	void onlyWorldDrawsUnderAPackLeaveTheShader() {
		for (boolean gui : new boolean[] {false, true}) {
			for (boolean shadow : new boolean[] {false, true}) {
				assertEquals(VoidedRoute.SHADER, VoidedRoute.choose(IrisCompat.State.ABSENT, gui, shadow));
				assertEquals(VoidedRoute.SHADER, VoidedRoute.choose(IrisCompat.State.NO_PACK, gui, shadow));
			}
		}
		assertEquals(VoidedRoute.PROJECTED, VoidedRoute.choose(IrisCompat.State.PACK, false, false));
		assertEquals(VoidedRoute.SHADER, VoidedRoute.choose(IrisCompat.State.PACK, true, false));
		assertEquals(VoidedRoute.NONE, VoidedRoute.choose(IrisCompat.State.PACK, false, true));
		assertEquals(VoidedRoute.NONE, VoidedRoute.choose(IrisCompat.State.PACK, true, true), "the shadow map is orthographic");
	}

	@Test
	void screenCoordinateIsTheShadersProjection() {
		float tan = (float) Math.tan(Math.toRadians(70) / 2);
		float aspect = 16f / 9f;
		float[] uv = new float[2];
		VoidedProjection.screenUv(0, 0, -4, tan, aspect, uv);
		assertArrayEquals(new float[] {0.5f, 0.5f}, uv, 1e-6f);
		// The top right corner of the view at any depth is (1, 1).
		for (float depth : new float[] {1, 7}) {
			VoidedProjection.screenUv(depth * tan * aspect, depth * tan, -depth, tan, aspect, uv);
			assertArrayEquals(new float[] {1f, 1f}, uv, 1e-5f);
		}
		VoidedProjection.screenUv(1, 1, 2, tan, aspect, uv);
		assertTrue(Float.isFinite(uv[0]) && uv[0] > 0.5f && uv[1] > 0.5f, "behind the camera stays finite and unflipped");
	}

	@Test
	void theAnchoredDomainHoldsWornPiecesAndItems() {
		float[] uv = new float[2];
		// Worn: part-local model pixels (armor inflation included) over 16; items: the slab in 0-1 item space.
		for (float[] p : new float[][] {{-9, -9, -9}, {9, 13, 9}, {-9, 13, 9}, {9, -9, -9}, {0, 0, 0}}) {
			VoidedProjection.anchorUv(p[0] / 16, p[1] / 16, p[2] / 16, uv);
			assertTrue(uv[0] > 0 && uv[0] < 1 && uv[1] > 0 && uv[1] < 1, Arrays.toString(p) + " -> " + Arrays.toString(uv));
		}
		for (float x : new float[] {0, 1}) {
			for (float y : new float[] {0, 1}) {
				for (float z : new float[] {7.5f / 16, 8.5f / 16}) {
					VoidedProjection.anchorUv(x, y, z, uv);
					assertTrue(uv[0] > 0 && uv[0] < 1 && uv[1] > 0 && uv[1] < 1, x + "," + y + "," + z);
				}
			}
		}
		// The offscreen pass's star coordinate at that uv is the anchored shader's (x + z, y + (x - z) / 2).
		VoidedProjection.anchorUv(0.3f, -0.2f, 0.1f, uv);
		assertEquals(0.4f, VoidedProjection.ANCHOR_MIN + uv[0] * VoidedProjection.ANCHOR_SPAN, 1e-6f);
		assertEquals(-0.1f, VoidedProjection.ANCHOR_MIN + uv[1] * VoidedProjection.ANCHOR_SPAN, 1e-6f);
	}

	@Test
	void theGpuLevelRuleIsTheTables() {
		for (int i = 0; i <= VoidedPackColor.FINE; i++) {
			float v = i / (float) VoidedPackColor.FINE;
			assertEquals(VoidedPackColor.levelOf(v), VoidedPackColor.glslLevel(v), "fine step " + i);
		}
		java.util.Random random = new java.util.Random(7);
		for (int n = 0; n < 100_000; n++) {
			float v = random.nextFloat() * 1.2f - 0.1f;
			assertEquals(VoidedPackColor.levelOf(v), VoidedPackColor.glslLevel(v), "value " + v);
		}
		String glsl = VoidedPackColor.glsl("Sampler3");
		assertTrue(glsl.contains("floor(clamp(c, 0.0, 1.0) * 4095.0 + 0.5)"), glsl);
		assertTrue(glsl.contains("floor(sqrt(fine / 4095.0) * 95.0 + 0.5)"), glsl);
		assertTrue(glsl.contains("texelFetch(Sampler3, ivec2((l.b % 12) * 96 + l.r, (l.b / 12) * 96 + l.g), 0)"), glsl);
	}

	@Test
	void theGpuTableIsWhatTheJavaInversePaints() {
		long start = System.nanoTime();
		int[] atlas = VoidedPackColor.lutAtlas();
		System.out.println("[Voided pack table] built in " + (System.nanoTime() - start) / 1_000_000 + " ms");
		assertEquals(VoidedPackColor.ATLAS_WIDTH * VoidedPackColor.ATLAS_HEIGHT, atlas.length);
		assertEquals(VoidedPackColor.LEVELS * VoidedPackColor.LEVELS * VoidedPackColor.LEVELS, atlas.length, "every level triple once");
		java.util.Random random = new java.util.Random(11);
		float[][] samples = new float[2000][];
		for (int n = 0; n < samples.length; n++) {
			samples[n] = new float[] {random.nextFloat(), random.nextFloat(), random.nextFloat()};
		}
		samples[0] = new float[] {0, 0, 0};
		samples[1] = new float[] {1, 1, 1};
		samples[2] = new float[] {5 / 255f, 2 / 255f, 23 / 255f};
		for (float[] c : samples) {
			// The texel the GLSL fetches for c, by its level rule and layout.
			int i = VoidedPackColor.glslLevel(c[0]), j = VoidedPackColor.glslLevel(c[1]), k = VoidedPackColor.glslLevel(c[2]);
			int x = (k % VoidedPackColor.TILES) * VoidedPackColor.LEVELS + i;
			int y = (k / VoidedPackColor.TILES) * VoidedPackColor.LEVELS + j;
			assertEquals(VoidedPackColor.paint(c[0], c[1], c[2]), atlas[y * VoidedPackColor.ATLAS_WIDTH + x], Arrays.toString(c));
		}
	}

	@Test
	void theOffscreenShaderIsThePatchedPortalThroughThePacksInverse() throws IOException {
		String vanilla;
		try (InputStream in = VoidedProjectedTest.class.getResourceAsStream("/assets/minecraft/shaders/core/rendertype_end_portal.fsh")) {
			vanilla = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		}
		String patched = VoidedShaderPatch.patch(vanilla).orElseThrow();
		String offscreen = VoidedShaderPatch.patchOffscreen(patched).orElseThrow();
		assertEquals(1, offscreen.split("void main\\(\\)", -1).length - 1, "one main");
		assertTrue(offscreen.contains("void trimsgalore_portal()"), offscreen);
		assertTrue(offscreen.contains("fragColor = trimsgalore_packColor(fragColor.rgb);"), offscreen);
		assertTrue(offscreen.contains("uniform sampler2D " + VoidedShaderPatch.PACK_LUT_SAMPLER + ";"));
		// Fog off: the macro comes after fog.glsl's include (its definition stays intact) and before the call.
		int macro = offscreen.indexOf("#define apply_fog(");
		assertTrue(macro > offscreen.indexOf("#include <minecraft:fog.glsl>") && macro < offscreen.indexOf("fragColor = apply_fog("), offscreen);
		// Everything else is the patched shader: strip colors, scale, range, sky.
		assertTrue(offscreen.contains("trimsgalore_layerColor(int(i))") && offscreen.contains("trimsgalore_scaled(texProj0)"));
		assertTrue(VoidedShaderPatch.patchOffscreen("void f() {}").isEmpty());
		String vertex = VoidedShaderPatch.offscreenVertex();
		assertTrue(vertex.contains("texProj0 = vec4(uv, 0.0, 1.0);"), vertex);
		assertTrue(vertex.contains("if (texelFetch(Sampler2, ivec2(" + VoidedColors.TEXELS + ", 0), 0).g > 0.5)"), vertex);
		assertTrue(vertex.contains("texProj0.xy = -2.0 + uv * 4.0;"), vertex);
	}

	@Test
	void theBlackVoidIsThePacksFogAndWhatItCantShowClamps() {
		assertArrayEquals(new double[] {4.66, 5.51, 7.14}, VoidedPackColor.shown(0, 0, 0), 0.05);
		assertEquals(0xFF000000, VoidedPackColor.paint(0f, 0f, 0f));
		assertEquals(0xFFFFFFFF, VoidedPackColor.paint(1f, 1f, 1f));
		assertEquals(0xFFFFFFFF, VoidedPackColor.paint(1.5f, 2f, 1.5f));
		assertEquals(201.5, VoidedPackColor.shown(255, 255, 255)[1], 0.5);
	}

	@Test
	void paintedColorsShowAsWanted() {
		int[] values = {10, 16, 23, 40, 64, 96, 140, 180};
		for (int r : values) {
			for (int g : values) {
				for (int b : values) {
					double[] painted = VoidedPackColor.painted(r, g, b);
					double[] shown = VoidedPackColor.shown(painted[0], painted[1], painted[2]);
					boolean reachable = Arrays.stream(painted).allMatch(c -> c > 0.01 && c < 254.99);
					if (reachable) {
						assertArrayEquals(new double[] {r, g, b}, shown, 0.5, r + "," + g + "," + b);
					}
					if (r == g && g == b) {
						assertTrue(reachable, "every gray here can be shown: " + r);
					}
				}
			}
		}
		// Through the table, rounded to whole painted values: the dim sky tints and a light background.
		for (int[] wanted : new int[][] {{5, 2, 23}, {3, 12, 21}, {16, 19, 20}, {23, 4, 0}, {60, 60, 70}, {180, 175, 160}}) {
			int argb = VoidedPackColor.paint(wanted[0] / 255f, wanted[1] / 255f, wanted[2] / 255f);
			double[] shown = VoidedPackColor.shown((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF);
			double[] floor = VoidedPackColor.shown(0, 0, 0);
			for (int c = 0; c < 3; c++) {
				assertEquals(Math.max(wanted[c], floor[c]), shown[c], 2.5, Arrays.toString(wanted) + " shows " + Arrays.toString(shown));
			}
		}
	}
}
