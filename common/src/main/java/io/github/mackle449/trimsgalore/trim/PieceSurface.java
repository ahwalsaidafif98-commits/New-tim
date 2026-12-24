package io.github.mackle449.trimsgalore.trim;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * The surface topology of an armor piece: for every sheet cell on one of the piece's {@link PieceRegions.Box}es,
 * its four neighbors on the folded cube (up, down, left, right in sheet terms), so a neighbor across a face seam is
 * the cell that touches it on the model, not the one next to it on the sheet.
 *
 * <p>Unwrap (vanilla cube UVs, see {@link PieceRegions}): the four side faces right, front, left, back form a ring
 * (left/right wrap around it). The top face's bottom row touches the front's top row, its left column the right
 * face, its right column the left face and its top row the back (mirrored). The bottom face is laid out with the
 * front at its top row: top row to the front's bottom row, left column to the right face, right column to the left
 * face, bottom row to the back (mirrored). Neighbors are symmetric. Different boxes of a piece never touch.
 * Pure; no Minecraft state.
 */
public final class PieceSurface {
	public static final int UP = 0;
	public static final int DOWN = 1;
	public static final int LEFT = 2;
	public static final int RIGHT = 3;

	private static final Map<EquipmentSlot, PieceSurface> CACHE = new EnumMap<>(EquipmentSlot.class);

	private final int layer;
	/** Neighbor cell index per cell and direction ({@code index * 4 + dir}); -1 for cells off the surface. */
	private final int[] neighbors;
	/** The surface's cell indices, in sheet order. */
	private final int[] cells;

	private PieceSurface(int layer, int[] neighbors, int[] cells) {
		this.layer = layer;
		this.neighbors = neighbors;
		this.cells = cells;
	}

	/** The surface of an armor slot's piece, or null for a slot without one. */
	public static synchronized PieceSurface of(EquipmentSlot slot) {
		if (!PieceRegions.isArmorSlot(slot)) {
			return null;
		}
		return CACHE.computeIfAbsent(slot, s -> build(PieceRegions.boxes(s)));
	}

	public int layer() {
		return layer;
	}

	/** Cell indices ({@code y * 64 + x}) of the surface, in sheet order. */
	public int[] cells() {
		return cells.clone();
	}

	public int cellCount() {
		return cells.length;
	}

	public int cell(int i) {
		return cells[i];
	}

	/** The neighbor of cell index {@code cell} in direction {@code dir}, or -1 if the cell is not on the surface. */
	public int neighbor(int cell, int dir) {
		return neighbors[cell * 4 + dir];
	}

	private static PieceSurface build(java.util.List<PieceRegions.Box> boxes) {
		int[] nb = new int[Cells.COUNT * 4];
		java.util.Arrays.fill(nb, -1);
		for (PieceRegions.Box box : boxes) {
			addBox(nb, box);
		}
		int count = 0;
		for (int i = 0; i < Cells.COUNT; i++) {
			if (nb[i * 4] >= 0) {
				count++;
			}
		}
		int[] cells = new int[count];
		int n = 0;
		for (int i = 0; i < Cells.COUNT; i++) {
			if (nb[i * 4] >= 0) {
				cells[n++] = i;
			}
		}
		return new PieceSurface(boxes.getFirst().layer(), nb, cells);
	}

	private static int idx(int x, int y) {
		return y * Cells.WIDTH + x;
	}

	private static void set(int[] nb, int cell, int up, int down, int left, int right) {
		nb[cell * 4 + UP] = up;
		nb[cell * 4 + DOWN] = down;
		nb[cell * 4 + LEFT] = left;
		nb[cell * 4 + RIGHT] = right;
	}

	private static void addBox(int[] nb, PieceRegions.Box b) {
		int u = b.u();
		int v = b.v();
		int w = b.w();
		int h = b.h();
		int d = b.d();
		int ring = 2 * d + 2 * w;
		int sideTop = v + d;
		int sideBottom = sideTop + h - 1;
		// Side ring; the up links of its top row and down links of its bottom row come from the caps below.
		for (int y = sideTop; y <= sideBottom; y++) {
			for (int x = u; x < u + ring; x++) {
				set(nb, idx(x, y), y > sideTop ? idx(x, y - 1) : -1, y < sideBottom ? idx(x, y + 1) : -1,
					idx(u + Math.floorMod(x - 1 - u, ring), y), idx(u + Math.floorMod(x + 1 - u, ring), y));
			}
		}
		// Top: rows r = 0 (back) .. d-1 (front).
		for (int r = 0; r < d; r++) {
			for (int c = 0; c < w; c++) {
				int x = u + d + c;
				int y = v + r;
				int up = r > 0 ? idx(x, y - 1) : idx(u + 2 * d + w + (w - 1 - c), sideTop);
				int down = r < d - 1 ? idx(x, y + 1) : idx(u + d + c, sideTop);
				int left = c > 0 ? idx(x - 1, y) : idx(u + r, sideTop);
				int right = c < w - 1 ? idx(x + 1, y) : idx(u + d + w + (d - 1 - r), sideTop);
				set(nb, idx(x, y), up, down, left, right);
				linkCap(nb, idx(x, y), new int[] {up, down, left, right}, sideTop, UP);
			}
		}
		// Bottom: rows r = 0 (front) .. d-1 (back).
		for (int r = 0; r < d; r++) {
			for (int c = 0; c < w; c++) {
				int x = u + d + w + c;
				int y = v + r;
				int up = r > 0 ? idx(x, y - 1) : idx(u + d + c, sideBottom);
				int down = r < d - 1 ? idx(x, y + 1) : idx(u + 2 * d + w + (w - 1 - c), sideBottom);
				int left = c > 0 ? idx(x - 1, y) : idx(u + d - 1 - r, sideBottom);
				int right = c < w - 1 ? idx(x + 1, y) : idx(u + d + w + r, sideBottom);
				set(nb, idx(x, y), up, down, left, right);
				linkCap(nb, idx(x, y), new int[] {up, down, left, right}, sideBottom, DOWN);
			}
		}
	}

	/** Points the side cells a cap cell reaches across its edge back at the cap cell. */
	private static void linkCap(int[] nb, int capCell, int[] targets, int sideRow, int sideDir) {
		for (int t : targets) {
			if (t / Cells.WIDTH == sideRow) {
				nb[t * 4 + sideDir] = capCell;
			}
		}
	}
}
