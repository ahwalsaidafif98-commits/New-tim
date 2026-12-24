package io.github.mackle449.trimsgalore.client.render.design;

import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.PieceRegions;
import io.github.mackle449.trimsgalore.trim.PieceSurface;
import java.util.ArrayDeque;
import java.util.HashSet;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * Procedural shading for drawn designs (pure: no Minecraft client classes). Turns one {@link Cells} layer into a
 * 64x32 ARGB grayscale base texture in the vanilla trim grayscale key, so palettes, dust and every style apply
 * to a design exactly as to a vanilla pattern texture.
 *
 * <p><b>Grayscale key</b> (vanilla {@code palettes/trim_base}): shade 0..7 = gray 224, 192, ..., 0 (0 lightest).
 *
 * <p><b>Why this scheme</b> (study of the 18 vanilla patterns, tuned by eye with the user, 2026-11-10): vanilla
 * strokes ramp in shade along their length from dark ends, corners and junctions; a piece is lit like a cylinder
 * (shade measured per face: front lightest, sides darkest, front/back edges darker than their centre); long plain
 * runs carry slow structured noise rather than a flat shade; a few lit cells glint. Hand shading cannot be
 * predicted pixel by pixel, so this matches the <i>look</i>. That result is the base shade; the user's votes of
 * 2026-12-19 then picked relighting and tidying every drawn shape on top of it. So a cell's shade depends on its
 * whole connected shape (4-neighbors on the piece surface); disjoint shapes, and different armor pieces, still
 * never affect each other.
 *
 * <p><b>Algorithm</b>, per armor piece on its folded surface ({@link PieceSurface}: neighbors cross face seams, so
 * a stroke over an edge shades as one stroke); the mask is the drawn cells, pinned ones included:
 * <ol>
 * <li>A cell is <i>thick</i> if some vertical and some horizontal neighbor and that vertical neighbor's horizontal
 *     neighbor are all drawn (a fully drawn 2x2 around it); else <i>thin</i>.
 * <li>Thin anchors: tip (at most 1 drawn neighbor) {@link #ANCHOR_TIP}, corner (2, not opposite)
 *     {@link #ANCHOR_CORNER}, junction (3 or more) {@link #ANCHOR_JUNCTION}. Each spreads over drawn thin cells up
 *     to {@link #CAP} steps, losing {@link #STEP} per step; a cell keeps the best.
 * <li>Base: thin cells take the anchor value (at least {@link #FAR}), minus {@link #OPEN_UP} if open above, plus
 *     {@link #OPEN_DOWN} if open below. Thick cells run a top-left-to-bottom-right gradient from the drawn run
 *     lengths (capped at {@link #CAP}) from {@link #THICK_LIGHT} to {@link #THICK_DARK}.
 * <li>Wrap light by face ({@link #WRAP}) plus {@link #WRAP_EDGE} times the distance from the centre on front/back.
 * <li>One smoothing pass with self weight {@link #SELF_WEIGHT}.
 * <li>Structured noise: hash noise blurred {@link #NOISE_SMOOTH} times over drawn neighbors, added with
 *     {@link #NOISE_AMP} * {@link #NOISE_GAIN} and damped on anchors ({@link #CTX_ANCHOR}) and next to them
 *     ({@link #CTX_NEAR}).
 * <li>Shade = round half up of the value stretched around {@link #MID} (by {@link #STRETCH_LOW} below it,
 *     {@link #CONTRAST} above) and shifted by {@link #SHIFT}, clamped to 0..7. (The prototype used Python's
 *     banker's rounding; half-up differs only on exact .5 ties.)
 * <li>Glints: cells whose pre-noise value is under {@link #GLINT_LIT} become shade 0 with hash chance
 *     {@link #GLINT_RATE}.
 * </ol>
 * Then {@link DesignRelight}, per connected shape, on the base shades 0..7:
 * <ol start="9">
 * <li>More light from above, by height within the shape.
 * <li>Rounded: pulled toward the lighting of a soap film stretched over the shape.
 * <li>Light per shape: on each box face, a sweep along the light direction that runs longest along the shape.
 * <li>Clamp, round half up, then tidy in checkerboard order: each cell takes the shade that costs least (distance
 *     from the lit value, harsh steps, specks, flat blocks, long equal runs).
 * </ol>
 * A pinned cell ({@link Cells#pinned}) keeps its shade exactly; it counts as drawn for the whole computation and
 * as a neighbor in the tidy costs.
 * Cells on no piece surface stay transparent (ARGB 0). All tuning constants live here, not in player settings.
 */
public final class DesignShader {
	public static final int SHADES = 8;
	static final double ANCHOR_TIP = 2.0;
	static final double ANCHOR_CORNER = 2.8;
	static final double ANCHOR_JUNCTION = 3.4;
	static final double STEP = 0.9;
	static final int CAP = 4;
	static final double FAR = 1.0;
	static final double OPEN_UP = 1.2;
	static final double OPEN_DOWN = 1.3;
	static final double THICK_LIGHT = 0.6;
	static final double THICK_DARK = 3.6;
	/** Wrap light per box face, in the order top, bottom, right, front, left, back. */
	static final double[] WRAP = {-0.5, 0.3, 0.4, -0.7, 0.6, -0.2};
	static final double WRAP_EDGE = 0.8;
	static final double SELF_WEIGHT = 3.0;
	static final int NOISE_SMOOTH = 2;
	static final double NOISE_AMP = 0.7;
	static final double NOISE_GAIN = 1.8;
	static final double CTX_ANCHOR = 0.3;
	static final double CTX_NEAR = 0.6;
	static final double MID = 1.6;
	static final double STRETCH_LOW = 2.0;
	static final double CONTRAST = 1.5;
	static final double SHIFT = -0.3;
	static final double GLINT_LIT = 1.2;
	static final double GLINT_RATE = 0.12;
	private static final EquipmentSlot[] PIECES = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	/** Gray of shade 0 and the step between shades (vanilla trim_base: 224, 192, ..., 0). */
	private static final int GRAY_TOP = 224;
	private static final int GRAY_STEP = 32;

	private DesignShader() {
	}

	/** The key gray of palette shade 0..7. */
	public static int gray(int shade) {
		return GRAY_TOP - GRAY_STEP * shade;
	}

	/** The palette shade 0..7 whose key gray is {@code gray}, or -1 if it is not one of the 8 keys. */
	public static int shadeOf(int gray) {
		int diff = GRAY_TOP - gray;
		return diff >= 0 && diff % GRAY_STEP == 0 && diff / GRAY_STEP < SHADES ? diff / GRAY_STEP : -1;
	}

	/** Opaque ARGB of palette shade 0..7 in the key grayscale. */
	public static int argb(int shade) {
		int g = gray(shade);
		return 0xFF000000 | (g << 16) | (g << 8) | g;
	}

	/**
	 * The shaded 64x32 base texture (row-major ARGB, {@link Cells#COUNT} entries) of one design layer (1 or 2);
	 * alpha 0 where the cell is empty or on no piece's surface.
	 */
	public static int[] shade(Cells cells, int layer) {
		int[] out = new int[Cells.COUNT];
		for (EquipmentSlot piece : PIECES) {
			PieceSurface surface = PieceSurface.of(piece);
			if (surface.layer() == layer) {
				shadePiece(cells, surface, piece, out);
			}
		}
		return out;
	}

	private static boolean drawn(Cells cells, int index) {
		return index >= 0 && cells.get(index % Cells.WIDTH, index / Cells.WIDTH) != Cells.EMPTY;
	}

	/** Hash noise in 0..1 of a cell and a salt (32-bit unsigned arithmetic). */
	static double h01(int x, int y, int salt) {
		long m = 0xFFFFFFFFL;
		long h = (x * 374761393L + y * 668265263L + salt * 2246822519L) & m;
		h = ((h ^ (h >>> 13)) * 1274126177L) & m;
		h ^= h >>> 16;
		return h / 4294967295.0;
	}

	/** The six face rectangles {x, y, width, height} of a box: top, bottom, right, front, left, back. */
	static int[][] faces(PieceRegions.Box b) {
		int u = b.u();
		int v = b.v();
		int w = b.w();
		int h = b.h();
		int d = b.d();
		return new int[][] {{u + d, v, w, d}, {u + d + w, v, w, d}, {u, v + d, d, h}, {u + d, v + d, w, h},
			{u + d + w, v + d, d, h}, {u + 2 * d + w, v + d, w, h}};
	}

	/** Wrap light of a cell: its face's offset, plus the distance from the centre on front and back faces. */
	private static double wrap(EquipmentSlot piece, int cell) {
		int x = cell % Cells.WIDTH;
		int y = cell / Cells.WIDTH;
		for (PieceRegions.Box b : PieceRegions.boxes(piece)) {
			int[][] faces = faces(b);
			for (int i = 0; i < 6; i++) {
				int[] f = faces[i];
				if (x >= f[0] && x < f[0] + f[2] && y >= f[1] && y < f[1] + f[3]) {
					double offset = WRAP[i];
					if (i == 3 || i == 5) {
						offset += WRAP_EDGE * Math.abs(2 * ((x - f[0] + 0.5) / f[2] - 0.5));
					}
					return offset;
				}
			}
		}
		return 0;
	}

	private static boolean in(boolean[] mask, int cell) {
		return cell >= 0 && mask[cell];
	}

	private static boolean[] filled(PieceSurface surface, boolean[] mask, int c) {
		boolean[] f = new boolean[4];
		for (int dir = 0; dir < 4; dir++) {
			f[dir] = in(mask, surface.neighbor(c, dir));
		}
		return f;
	}

	private static void shadePiece(Cells cells, PieceSurface surface, EquipmentSlot piece, int[] out) {
		int n = surface.cellCount();
		boolean[] mask = new boolean[Cells.COUNT];
		int count = 0;
		for (int i = 0; i < n; i++) {
			int c = surface.cell(i);
			if (drawn(cells, c)) {
				mask[c] = true;
				count++;
			}
		}
		if (count == 0) {
			return;
		}
		int[] list = new int[count];
		int k = 0;
		for (int i = 0; i < n; i++) {
			if (mask[surface.cell(i)]) {
				list[k++] = surface.cell(i);
			}
		}
		// 1. Thick cells: a fully drawn 2x2 around them.
		boolean[] thick = new boolean[Cells.COUNT];
		int[][] corners = {{PieceSurface.UP, PieceSurface.LEFT}, {PieceSurface.UP, PieceSurface.RIGHT},
			{PieceSurface.DOWN, PieceSurface.LEFT}, {PieceSurface.DOWN, PieceSurface.RIGHT}};
		for (int c : list) {
			for (int[] ab : corners) {
				int q1 = surface.neighbor(c, ab[0]);
				int q2 = surface.neighbor(c, ab[1]);
				if (in(mask, q1) && in(mask, q2) && in(mask, surface.neighbor(q1, ab[1]))) {
					thick[c] = true;
					break;
				}
			}
		}
		// 2. Anchors among thin cells, spread along thin drawn cells.
		boolean[] anchor = new boolean[Cells.COUNT];
		double[] best = new double[Cells.COUNT];
		boolean[] hasBest = new boolean[Cells.COUNT];
		for (int a : list) {
			if (thick[a]) {
				continue;
			}
			boolean[] fl = filled(surface, mask, a);
			int cnt = (fl[0] ? 1 : 0) + (fl[1] ? 1 : 0) + (fl[2] ? 1 : 0) + (fl[3] ? 1 : 0);
			double value;
			if (cnt <= 1) {
				value = ANCHOR_TIP;
			} else if (cnt == 2 && !((fl[PieceSurface.UP] && fl[PieceSurface.DOWN]) || (fl[PieceSurface.LEFT] && fl[PieceSurface.RIGHT]))) {
				value = ANCHOR_CORNER;
			} else if (cnt >= 3) {
				value = ANCHOR_JUNCTION;
			} else {
				continue;
			}
			anchor[a] = true;
			ArrayDeque<int[]> queue = new ArrayDeque<>();
			HashSet<Integer> seen = new HashSet<>();
			queue.add(new int[] {a, 0});
			seen.add(a);
			while (!queue.isEmpty()) {
				int[] pd = queue.poll();
				double v = value - STEP * pd[1];
				if (!hasBest[pd[0]] || v > best[pd[0]]) {
					best[pd[0]] = v;
					hasBest[pd[0]] = true;
				}
				if (pd[1] == CAP) {
					continue;
				}
				for (int dir = 0; dir < 4; dir++) {
					int m = surface.neighbor(pd[0], dir);
					if (in(mask, m) && !thick[m] && seen.add(m)) {
						queue.add(new int[] {m, pd[1] + 1});
					}
				}
			}
		}
		// 3-4. Base value plus wrap light.
		double[] val = new double[Cells.COUNT];
		for (int c : list) {
			double v;
			if (thick[c]) {
				int[] run = new int[4];
				for (int dir = 0; dir < 4; dir++) {
					int q = c;
					while (run[dir] < CAP && in(mask, surface.neighbor(q, dir))) {
						q = surface.neighbor(q, dir);
						run[dir]++;
					}
				}
				int tot = run[0] + run[1] + run[2] + run[3];
				double t = tot > 0 ? (double) (run[PieceSurface.UP] + run[PieceSurface.LEFT]) / tot : 0.5;
				v = THICK_LIGHT + (THICK_DARK - THICK_LIGHT) * t;
			} else {
				boolean[] fl = filled(surface, mask, c);
				v = Math.max(hasBest[c] ? best[c] : FAR, FAR);
				if (!fl[PieceSurface.UP]) {
					v -= OPEN_UP;
				}
				if (!fl[PieceSurface.DOWN]) {
					v += OPEN_DOWN;
				}
			}
			val[c] = v + wrap(piece, c);
		}
		// 5. One smoothing pass.
		double[] smooth = val.clone();
		for (int c : list) {
			double sum = SELF_WEIGHT * val[c];
			double wt = SELF_WEIGHT;
			for (int dir = 0; dir < 4; dir++) {
				int q = surface.neighbor(c, dir);
				if (in(mask, q)) {
					sum += val[q];
					wt++;
				}
			}
			smooth[c] = sum / wt;
		}
		// 6. Structured noise.
		double[] noise = new double[Cells.COUNT];
		for (int c : list) {
			noise[c] = h01(c % Cells.WIDTH, c / Cells.WIDTH, 1) * 2 - 1;
		}
		for (int pass = 0; pass < NOISE_SMOOTH; pass++) {
			double[] next = noise.clone();
			for (int c : list) {
				double sum = noise[c];
				double wt = 1;
				for (int dir = 0; dir < 4; dir++) {
					int q = surface.neighbor(c, dir);
					if (in(mask, q)) {
						sum += noise[q];
						wt++;
					}
				}
				next[c] = sum / wt;
			}
			noise = next;
		}
		int[] base = new int[count];
		for (int i = 0; i < count; i++) {
			int c = list[i];
			int x = c % Cells.WIDTH;
			int y = c / Cells.WIDTH;
			double ctx = 1.0;
			if (anchor[c]) {
				ctx = CTX_ANCHOR;
			} else {
				for (int dir = 0; dir < 4; dir++) {
					int q = surface.neighbor(c, dir);
					if (q >= 0 && anchor[q]) {
						ctx = CTX_NEAR;
						break;
					}
				}
			}
			double v = smooth[c] + NOISE_AMP * NOISE_GAIN * noise[c] * ctx;
			// 7. Stretch, shift, round half up.
			double stretched = Math.max(MID + (v - MID) * (v < MID ? STRETCH_LOW : CONTRAST) + SHIFT, 0);
			int shade = Math.max(0, Math.min(SHADES - 1, (int) Math.floor(stretched + 0.5)));
			// 8. Glints.
			if (smooth[c] < GLINT_LIT && h01(x, y, 7) < GLINT_RATE) {
				shade = 0;
			}
			base[i] = shade;
		}
		// 9-12. Relight and tidy each shape; pinned cells keep their shade.
		int[] shades = DesignRelight.relight(cells, surface, piece, list, base);
		for (int i = 0; i < count; i++) {
			out[list[i]] = argb(shades[i]);
		}
	}
}
