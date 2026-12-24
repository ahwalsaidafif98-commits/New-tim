package io.github.mackle449.trimsgalore.client.render.design;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.PieceSurface;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.EquipmentSlot;
import org.junit.jupiter.api.Test;

class DesignShaderTest {
	private static Cells fill(Cells cells, int x, int y, int w, int h, int value) {
		for (int cy = y; cy < y + h; cy++) {
			for (int cx = x; cx < x + w; cx++) {
				cells = cells.with(cx, cy, value);
			}
		}
		return cells;
	}

	private static int gray(int[] px, int x, int y) {
		return px[y * Cells.WIDTH + x] & 0xFF;
	}

	private static int alpha(int[] px, int x, int y) {
		return px[y * Cells.WIDTH + x] >>> 24;
	}

	/** One line of the reference fixture: a design layer and the pixels it must shade to. */
	private record Expected(String name, int layer, Cells cells, int[] px, int count) {
	}

	private static List<Expected> fixture() throws IOException {
		List<Expected> lines = new ArrayList<>();
		try (InputStream in = DesignShaderTest.class.getResourceAsStream("/design/shading.txt")) {
			for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
				if (line.isBlank() || line.startsWith("#")) {
					continue;
				}
				String[] parts = line.split(" ");
				Cells cells = Cells.empty();
				int[] px = new int[Cells.COUNT];
				String[] drawn = parts[2].split(",");
				for (String entry : drawn) {
					String[] f = entry.split(":");
					int i = Integer.parseInt(f[0]);
					cells = cells.with(i % Cells.WIDTH, i / Cells.WIDTH, Integer.parseInt(f[1]));
					px[i] = DesignShader.argb(Integer.parseInt(f[2]));
				}
				lines.add(new Expected(parts[0], Integer.parseInt(parts[1]), cells, px, drawn.length));
			}
		}
		return lines;
	}

	@Test
	void matchesTheReferenceShades() throws IOException {
		int compared = 0;
		for (Expected e : fixture()) {
			assertArrayEquals(e.px(), DesignShader.shade(e.cells(), e.layer()), e.name() + " " + e.layer());
			compared += e.count();
		}
		assertEquals(2535, compared);
	}

	@Test
	void wholeLayerEqualsEachPieceShadedAlone() throws IOException {
		for (Expected e : fixture()) {
			if (e.layer() != 1) {
				continue;
			}
			int[] combined = new int[Cells.COUNT];
			for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.FEET}) {
				Cells alone = Cells.empty();
				for (int i : PieceSurface.of(slot).cells()) {
					alone = alone.with(i % Cells.WIDTH, i / Cells.WIDTH, e.cells().get(i % Cells.WIDTH, i / Cells.WIDTH));
				}
				int[] px = DesignShader.shade(alone, 1);
				for (int i = 0; i < Cells.COUNT; i++) {
					combined[i] |= px[i];
				}
			}
			assertArrayEquals(DesignShader.shade(e.cells(), 1), combined, e.name());
		}
	}

	@Test
	void emptyCellsStayTransparent() {
		int[] px = DesignShader.shade(fill(Cells.empty(), 8, 8, 8, 8, Cells.DRAWN), 1);
		assertEquals(0, px[0]);
		assertEquals(0, alpha(px, 20, 3)); // empty cell inside a region
		assertEquals(0xFF, alpha(px, 10, 10));
		int[] none = DesignShader.shade(Cells.empty(), 1);
		for (int p : none) {
			assertEquals(0, p);
		}
	}

	@Test
	void pinnedCellsReadBackTheirShade() {
		Cells cells = fill(Cells.empty(), 8, 8, 8, 8, Cells.DRAWN);
		for (int shade = 0; shade < 8; shade++) {
			cells = cells.with(8 + shade, 12, Cells.pinned(shade));
		}
		int[] px = DesignShader.shade(cells, 1);
		for (int shade = 0; shade < 8; shade++) {
			assertEquals(DesignShader.argb(shade), px[12 * Cells.WIDTH + 8 + shade]);
			assertEquals(224 - 32 * shade, gray(px, 8 + shade, 12));
		}
	}

	private static int shade(int[] px, int x, int y) {
		return DesignShader.shadeOf(gray(px, x, y));
	}

	@Test
	void strokeOverAnEdgeHasNoBreakLargerThanOneShade() {
		// A row on the chest's right face (16..19) continuing onto the front (20..27): shades step by at most one
		// across the seam.
		int[] px = DesignShader.shade(fill(Cells.empty(), 16, 24, 12, 1, Cells.DRAWN), 1);
		int jump = Math.abs(shade(px, 19, 24) - shade(px, 20, 24));
		assertTrue(jump <= 1, "seam jump " + jump);
	}

	@Test
	void squareReadsLightestTopLeftAndDarkestBottomRight() {
		// A 2x2 square on the chest front (chest-front cells x 20..27, y 20..31).
		int[] px = DesignShader.shade(fill(Cells.empty(), 23, 25, 2, 2, Cells.DRAWN), 1);
		int tl = shade(px, 23, 25);
		int tr = shade(px, 24, 25);
		int bl = shade(px, 23, 26);
		int br = shade(px, 24, 26);
		assertTrue(tl <= tr && tl <= bl && br >= tr && br >= bl && tl < br, tl + " " + tr + " / " + bl + " " + br);
	}

	@Test
	void shadingIsDeterministic() {
		Cells cells = fill(fill(Cells.empty(), 20, 24, 8, 1, Cells.DRAWN), 22, 22, 3, 5, Cells.DRAWN);
		assertEquals(java.util.Arrays.toString(DesignShader.shade(cells, 1)), java.util.Arrays.toString(DesignShader.shade(cells, 1)));
	}

	@Test
	void disjointRegionsDoNotAffectEachOther() {
		// A stroke on the chest front, alone vs. with a blob elsewhere on the front and one on another chest face.
		Cells stroke = fill(Cells.empty(), 20, 24, 6, 1, Cells.DRAWN);
		Cells both = fill(fill(stroke, 21, 30, 4, 2, Cells.DRAWN), 32, 28, 4, 3, Cells.DRAWN);
		int[] alone = DesignShader.shade(stroke, 1);
		int[] withOthers = DesignShader.shade(both, 1);
		for (int x = 20; x < 26; x++) {
			assertEquals(alone[24 * Cells.WIDTH + x], withOthers[24 * Cells.WIDTH + x], "x " + x);
		}
	}

	@Test
	void outputsOnlyTheEightKeyGrays() {
		Cells cells = Cells.empty();
		cells = fill(cells, 8, 8, 8, 8, Cells.DRAWN);
		cells = fill(cells, 0, 20, 4, 4, Cells.DRAWN);
		cells = cells.with(10, 10, Cells.pinned(3)).with(9, 9, Cells.pinned(7));
		for (int layer = 1; layer <= 2; layer++) {
			for (int p : DesignShader.shade(cells, layer)) {
				if (p == 0) {
					continue;
				}
				assertEquals(0xFF, p >>> 24);
				int g = p & 0xFF;
				assertEquals(g, (p >> 8) & 0xFF);
				assertEquals(g, (p >> 16) & 0xFF);
				assertTrue(DesignShader.shadeOf(g) >= 0, "gray " + g);
			}
		}
	}

	@Test
	void layersAreIndependentAndCellsOutsideRegionsIgnored() {
		Cells cells = fill(Cells.empty(), 8, 8, 8, 8, Cells.DRAWN).with(60, 2, Cells.DRAWN); // (60,2) is in no region
		int[] l1 = DesignShader.shade(cells, 1);
		assertEquals(0, alpha(l1, 60, 2));
		// Leggings layer shares the body/legs regions but not the head, so the head cells give nothing on layer 2.
		for (int p : DesignShader.shade(cells, 2)) {
			assertEquals(0, p);
		}
	}
}
