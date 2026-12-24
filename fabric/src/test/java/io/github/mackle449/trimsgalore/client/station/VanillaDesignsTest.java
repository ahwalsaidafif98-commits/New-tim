package io.github.mackle449.trimsgalore.client.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.design.DesignShader;
import io.github.mackle449.trimsgalore.client.render.design.DesignTextureCache;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.PieceRegions;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.world.entity.EquipmentSlot;
import org.junit.jupiter.api.Test;

class VanillaDesignsTest {
	private static final int[] KEYS = IntStream.range(0, 8).map(DesignShader::argb).toArray();
	private static final String[] PATTERNS = {"bolt", "coast", "dune", "eye", "flow", "host", "raiser", "rib", "sentry",
		"shaper", "silence", "snout", "spire", "tide", "vex", "ward", "wayfinder", "wild"};

	@Test
	void theEightKeyColorsBecomeTheirPinnedShades() {
		int[] pixels = new int[Cells.COUNT];
		for (int shade = 0; shade < 8; shade++) {
			pixels[10 * Cells.WIDTH + 8 + shade] = KEYS[shade]; // helmet front, row 10
		}
		pixels[11 * Cells.WIDTH + 8] = 0xFFD0D0D0; // not a key: nearest is shade 0 (224) over shade 1 (192)
		pixels[11 * Cells.WIDTH + 9] = 0x00E0E0E0; // transparent
		pixels[0] = KEYS[3]; // outside every piece region
		Cells cells = VanillaDesigns.convert(Cells.WIDTH, Cells.HEIGHT, pixels, KEYS, 1);
		for (int shade = 0; shade < 8; shade++) {
			assertEquals(Cells.pinned(shade), cells.get(8 + shade, 10), "shade " + shade);
		}
		assertEquals(Cells.pinned(0), cells.get(8, 11));
		assertEquals(Cells.EMPTY, cells.get(9, 11));
		assertEquals(Cells.EMPTY, cells.get(0, 0));
		assertEquals(Cells.EMPTY, VanillaDesigns.convert(Cells.WIDTH, Cells.HEIGHT, pixels, KEYS, 2).get(8, 10),
			"layer 2 has no head region");
	}

	@Test
	void aLargerTextureIsReadCellByCell() {
		int[] pixels = new int[Cells.COUNT * 4];
		pixels[(10 * 2 + 1) * Cells.WIDTH * 2 + 8 * 2 + 1] = KEYS[5];
		assertEquals(Cells.pinned(5), VanillaDesigns.convert(128, 64, pixels, KEYS, 1).get(8, 10));
		assertTrue(VanillaDesigns.convert(100, 50, new int[5000], KEYS, 1).isEmpty());
	}

	/**
	 * Against the client jar's own textures: every vanilla pattern, loaded as a design, gives each piece the base the
	 * pattern itself has inside that piece's regions, including cells chainmail leaves open (never clipped to an armor).
	 */
	@Test
	void aLoadedVanillaDesignValidatesAndDrawsLikeThePattern() throws IOException {
		DesignTextureCache bases = new DesignTextureCache(CustomTrimTextureCache.DEFAULT_MAX_BYTES);
		int[][] chainmail = {texture("entity/equipment/humanoid/chainmail"), texture("entity/equipment/humanoid_leggings/chainmail")};
		int overHoles = 0;
		for (String pattern : PATTERNS) {
			int[] source1 = texture("trims/entity/humanoid/" + pattern);
			int[] source2 = texture("trims/entity/humanoid_leggings/" + pattern);
			TrimDesign design = new TrimDesign(Optional.of(pattern),
				VanillaDesigns.convert(Cells.WIDTH, Cells.HEIGHT, source1, KEYS, 1),
				VanillaDesigns.convert(Cells.WIDTH, Cells.HEIGHT, source2, KEYS, 2));
			assertTrue(design.validate().isSuccess(), pattern);
			for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
				int layer = slot == EquipmentSlot.LEGS ? 2 : 1;
				int[] source = layer == 1 ? source1 : source2;
				int[] base = bases.pixels(bases.base(design.partFor(slot).orElseThrow(), layer)).orElseThrow();
				for (PieceRegions.Region r : PieceRegions.regions(slot)) {
					for (int y = r.y(); y < r.y() + r.h(); y++) {
						for (int x = r.x(); x < r.x() + r.w(); x++) {
							int i = y * Cells.WIDTH + x;
							int expected = (source[i] >>> 24) == 0 ? 0 : source[i];
							assertEquals(expected, base[i], pattern + " " + slot + " at " + x + "," + y);
							if (expected != 0 && (chainmail[layer - 1][i] >>> 24) == 0) {
								overHoles++;
							}
						}
					}
				}
			}
		}
		assertTrue(overHoles > 0, "the patterns draw over chainmail's holes");
	}

	/** A 64x32 client-jar texture under {@code textures/} as ARGB. */
	private static int[] texture(String name) throws IOException {
		String path = "/assets/minecraft/textures/" + name + ".png";
		try (InputStream in = VanillaDesignsTest.class.getResourceAsStream(path)) {
			assertNotNull(in, path + " not on the test classpath");
			try (NativeImage image = NativeImage.read(in)) {
				int[] argb = new int[Cells.COUNT];
				for (int i = 0; i < argb.length; i++) {
					argb[i] = image.getPixel(i % Cells.WIDTH, i / Cells.WIDTH);
				}
				return argb;
			}
		}
	}
}
