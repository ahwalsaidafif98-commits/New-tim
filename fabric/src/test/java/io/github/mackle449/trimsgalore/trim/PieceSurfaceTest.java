package io.github.mackle449.trimsgalore.trim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.entity.EquipmentSlot;
import org.junit.jupiter.api.Test;

class PieceSurfaceTest {
	private static final EquipmentSlot[] PIECES = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final int[] OPPOSITE = {PieceSurface.DOWN, PieceSurface.UP, PieceSurface.RIGHT, PieceSurface.LEFT};

	private static int idx(int x, int y) {
		return y * Cells.WIDTH + x;
	}

	@Test
	void surfacesCoverTheRegionsAndNeighborsAreMutual() {
		for (EquipmentSlot slot : PIECES) {
			PieceSurface s = PieceSurface.of(slot);
			int area = PieceRegions.regions(slot).stream().mapToInt(r -> r.w() * r.h()).sum();
			assertEquals(area, s.cellCount(), slot.toString());
			for (int c : s.cells()) {
				for (int dir = 0; dir < 4; dir++) {
					int n = s.neighbor(c, dir);
					assertTrue(n >= 0, slot + " cell " + c + " dir " + dir);
					// Mutual: n has c as some neighbor (direction can turn across a cap edge).
					boolean back = false;
					for (int d2 = 0; d2 < 4; d2++) {
						back |= s.neighbor(n, d2) == c;
					}
					assertTrue(back, slot + " " + c + " -> " + n);
				}
			}
		}
		assertNull(PieceSurface.of(EquipmentSlot.MAINHAND));
	}

	@Test
	void seamsJoinTheFoldedCube() {
		PieceSurface head = PieceSurface.of(EquipmentSlot.HEAD); // box (0,0) 8x8x8
		assertEquals(idx(8, 8), head.neighbor(idx(8, 7), PieceSurface.DOWN)); // top's front row -> front's top row
		assertEquals(idx(8, 7), head.neighbor(idx(8, 8), PieceSurface.UP));
		assertEquals(idx(31, 12), head.neighbor(idx(0, 12), PieceSurface.LEFT)); // side ring wraps right -> back
		assertEquals(idx(0, 8), head.neighbor(idx(8, 0), PieceSurface.LEFT)); // top's back-left -> right face's back
		PieceSurface chest = PieceSurface.of(EquipmentSlot.CHEST);
		assertEquals(idx(20, 24), chest.neighbor(idx(19, 24), PieceSurface.RIGHT)); // right face -> front
		for (int dir = 0; dir < 4; dir++) {
			assertEquals(dir, OPPOSITE[OPPOSITE[dir]]);
		}
	}
}
