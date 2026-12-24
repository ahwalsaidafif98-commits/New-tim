package io.github.mackle449.trimsgalore.client.render.voided;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.render.SpecialPresets;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Voided's colors are remembered unchanged, and more color strips than planned no longer rewrite one every frame. */
class VoidedPerfTest {
	private static float[] vanilla() throws IOException {
		try (InputStream in = VoidedPerfTest.class.getResourceAsStream("/assets/minecraft/shaders/core/rendertype_end_portal.fsh")) {
			return VoidedShaderPatch.vanillaColors(new String(in.readAllBytes(), StandardCharsets.UTF_8)).orElseThrow();
		}
	}

	@Test
	void rememberedColorsAreTheDirectComputation() throws IOException {
		float[] vanilla = vanilla();
		VoidedColorMemo memo = new VoidedColorMemo();
		StyleEffect.EndPortal standard = new StyleEffect.EndPortal();
		StyleEffect.EndPortal special = (StyleEffect.EndPortal) SpecialPresets.presetSettings(standard);
		TrimPalette preset = SpecialPresets.voidedPalette(vanilla);
		for (StyleEffect.EndPortal settings : new StyleEffect.EndPortal[] {standard, special}) {
			for (TrimPalette palette : new TrimPalette[] {preset, SpecialPresets.RAINBOW8, SpecialPresets.OPAL}) {
				for (boolean uv : new boolean[] {false, true}) {
					float[] expected = VoidedColors.withSettings(
						VoidedColors.layerColors(palette, vanilla, settings.brightness(), settings.nearestShade(), settings.farthestShade()),
						settings.starSpeed(), uv, settings.starScale(), settings.layerMin(), settings.layerMax(), settings.background());
					float[] first = memo.get(palette, vanilla, settings, uv);
					assertArrayEquals(expected, first);
					assertSame(first, memo.get(TrimPalette.of(palette.colors().stream().mapToInt(i -> i).toArray()), vanilla, settings, uv));
				}
			}
		}
		float[] before = memo.get(preset, vanilla, standard, false);
		float[] recompiled = vanilla.clone();
		assertTrue(before != memo.get(preset, recompiled, standard, false), "a shader reload computes again");
	}

	@Test
	void moreStripsThanPlannedGetTheirOwnInsteadOfRewritingEveryFrame() {
		LeasePool<Integer> pool = new LeasePool<>(64, 256, 20);
		int writes = 0;
		Set<Integer> ids = new HashSet<>();
		for (int tick = 0; tick < 200; tick++) {
			for (int frame = 0; frame < 3; frame++) {
				ids.clear();
				for (int key = 0; key < 100; key++) { // 100 looks on screen at once
					LeasePool.Lease lease = pool.lease(key);
					assertTrue(ids.add(lease.id()), "two looks in one frame never share a strip");
					if (lease.write()) {
						writes++;
					}
				}
			}
			pool.tick();
		}
		assertEquals(100, writes, "each look is written once");
		assertEquals(100, pool.size());
		// Idle strips are taken over, so ids stay bounded as looks come and go.
		for (int key = 1000; key < 1100; key++) {
			for (int tick = 0; tick < 21; tick++) {
				pool.tick();
			}
			assertTrue(pool.lease(key).write());
		}
		assertEquals(100, pool.size());
		// At the hard limit the least recently used is taken over.
		LeasePool<Integer> small = new LeasePool<>(2, 3, 20);
		for (int key = 0; key < 10; key++) {
			small.lease(key);
		}
		assertEquals(3, small.size());
	}
}
