package io.github.mackle449.trimsgalore.client.render.design;

import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.PieceRegions;
import io.github.mackle449.trimsgalore.trim.PieceSurface;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * Second stage of {@link DesignShader} (pure): relights every connected drawn shape of one piece and tidies flat
 * groups and harsh steps. A port of the tested reference {@code final.js}: keep its order and arithmetic, so the
 * shades stay bit-identical (hence only {@code Math.sqrt} and literal light tables).
 */
final class DesignRelight {
	/** Rounded: a soap film over the shape, lit from above left (x, y, z). */
	static final int CUSHION_PASSES = 60;
	static final double[] LIGHT = {-.35, -.75, .56};
	static final double FLOOR = .12;
	/** Light per shape: x, y of the light for -5..75 degrees left of straight above. */
	static final double[][] TURNS = {{-.08716, .99619}, {.08716, .99619}, {.25882, .96593}, {.42262, .90631},
		{.57358, .81915}, {.70711, .70711}, {.81915, .57358}, {.90631, .42262}, {.96593, .25882}};
	/** Penalty per light direction, growing away from 22 degrees: |angle - 22| / 40. */
	static final double[] UPPER_LEFT = {27 / 40.0, 17 / 40.0, 7 / 40.0, 3 / 40.0, 13 / 40.0, 23 / 40.0, 33 / 40.0, 43 / 40.0, 53 / 40.0};
	static final double FROM_ABOVE = 1.3;
	static final double ROUND_MIX = .5;
	static final double ROUND_DEPTH = 1.5;
	static final double SWEEP = 1.9;
	static final double DARKEST = 6.6;
	/** Tidy costs: distance from the lit value, flat 2x2 blocks, long equal runs, harsh steps, lone specks. */
	static final double PULL = 1.6;
	static final double FLAT = 3;
	static final double RUN = .8;
	static final int RUN_FREE = 4;
	static final int RUN_MAX = 14;
	static final double STEP = 2.25;
	static final double SPECK = 1;
	static final int PASSES = 6;

	/** Drawn cells of the piece as sheet indices, in surface order; all arrays below are indexed like it. */
	private final int[] list;
	/** Drawn neighbor per index and direction ({@code i * 4 + dir}), or -1. */
	private final int[] nbr;
	private final int[] out;
	/** Scratch of the run search: a cell is seen if its mark equals the current stamp. */
	private final int[] queue;
	private final int[] mark;
	private int stamp;

	private DesignRelight(PieceSurface surface, int[] list) {
		int n = list.length;
		this.list = list;
		int[] index = new int[Cells.COUNT];
		Arrays.fill(index, -1);
		for (int i = 0; i < n; i++) {
			index[list[i]] = i;
		}
		nbr = new int[n * 4];
		for (int i = 0; i < n; i++) {
			for (int dir = 0; dir < 4; dir++) {
				int q = surface.neighbor(list[i], dir);
				nbr[i * 4 + dir] = q < 0 ? -1 : index[q];
			}
		}
		out = new int[n];
		queue = new int[n];
		mark = new int[n];
	}

	/**
	 * The final shades of one piece.
	 *
	 * @param list drawn cells in surface order
	 * @param base their shade 0..7 from the first stage, pins ignored
	 */
	static int[] relight(Cells cells, PieceSurface surface, EquipmentSlot piece, int[] list, int[] base) {
		DesignRelight r = new DesignRelight(surface, list);
		int n = list.length;
		// Position of each cell on its box face.
		double[] fx = new double[n];
		double[] fy = new double[n];
		int[] face = new int[n];
		int[] faceKey = new int[n];
		int[] pin = new int[n];
		List<PieceRegions.Box> boxes = PieceRegions.boxes(piece);
		for (int i = 0; i < n; i++) {
			int x = list[i] % Cells.WIDTH;
			int y = list[i] / Cells.WIDTH;
			for (int b = 0; b < boxes.size(); b++) {
				int[][] faces = DesignShader.faces(boxes.get(b));
				for (int f = 0; f < 6; f++) {
					int[] q = faces[f];
					if (x >= q[0] && x < q[0] + q[2] && y >= q[1] && y < q[1] + q[3]) {
						fx[i] = x - q[0] + .5;
						fy[i] = y - q[1] + .5;
						face[i] = f;
						faceKey[i] = b * 8 + f;
					}
				}
			}
			int cell = cells.get(x, y);
			pin[i] = cell >= 2 && cell <= Cells.MAX_VALUE ? cell - 2 : -1;
			r.out[i] = base[i];
		}
		boolean[] seen = new boolean[n];
		double[] t = new double[n];
		double[] h = new double[n];
		double[] lit = new double[n];
		int[] g = new int[n];
		for (int s = 0; s < n; s++) {
			if (seen[s]) {
				continue;
			}
			// The connected shape of s, in surface order.
			int size = 1;
			g[0] = s;
			seen[s] = true;
			for (int j = 0; j < size; j++) {
				for (int dir = 0; dir < 4; dir++) {
					int q = r.nbr[g[j] * 4 + dir];
					if (q >= 0 && !seen[q]) {
						seen[q] = true;
						g[size++] = q;
					}
				}
			}
			int[] shape = Arrays.copyOf(g, size);
			Arrays.sort(shape);
			for (int i : shape) {
				t[i] = base[i];
			}
			fromAbove(shape, face, fy, t);
			r.rounded(shape, h, lit, t);
			perFace(shape, faceKey, fx, fy, t);
			for (int i : shape) {
				t[i] = Math.max(0, Math.min(DARKEST, t[i]));
				r.out[i] = pin[i] >= 0 ? pin[i] : (int) Math.floor(t[i] + .5);
			}
			r.tidy(shape, pin, t);
		}
		return r.out;
	}

	/** More light from above: by height within the shape (a top face is above row 0, a bottom face below row 11). */
	private static void fromAbove(int[] shape, int[] face, double[] fy, double[] t) {
		double[] row = new double[shape.length];
		double lo = 99;
		double hi = -99;
		for (int j = 0; j < shape.length; j++) {
			int i = shape[j];
			row[j] = face[i] == 0 ? -1 : face[i] == 1 ? 12 : fy[i] - .5;
			lo = Math.min(lo, row[j]);
			hi = Math.max(hi, row[j]);
		}
		if (hi > lo) {
			for (int j = 0; j < shape.length; j++) {
				t[shape[j]] += FROM_ABOVE * ((row[j] - lo) / (hi - lo) - .5) * Math.min(1, (hi - lo) / 3);
			}
		}
	}

	private double height(double[] h, int q) {
		return q >= 0 ? Math.sqrt(h[q]) : 0;
	}

	/** Rounded: light a soap film stretched over the shape and pull the values toward it. */
	private void rounded(int[] shape, double[] h, double[] lit, double[] t) {
		for (int pass = 0; pass < CUSHION_PASSES; pass++) {
			for (int i : shape) {
				double v = 1;
				for (int dir = 0; dir < 4; dir++) {
					int q = nbr[i * 4 + dir];
					if (q >= 0) {
						v += h[q];
					}
				}
				h[i] = v / 4;
			}
		}
		double mean = 0;
		double meanT = 0;
		for (int i : shape) {
			double gx = (height(h, nbr[i * 4 + PieceSurface.RIGHT]) - height(h, nbr[i * 4 + PieceSurface.LEFT])) / 2;
			double gy = (height(h, nbr[i * 4 + PieceSurface.DOWN]) - height(h, nbr[i * 4 + PieceSurface.UP])) / 2;
			lit[i] = -(LIGHT[2] - gx * LIGHT[0] - gy * LIGHT[1]) / Math.sqrt(gx * gx + gy * gy + 1);
			mean += lit[i];
			meanT += t[i];
		}
		mean /= shape.length;
		meanT /= shape.length;
		double sd = 0;
		for (int i : shape) {
			sd += (lit[i] - mean) * (lit[i] - mean);
		}
		sd = Math.max(FLOOR, Math.sqrt(sd / shape.length));
		double mix = ROUND_MIX * Math.min(1, shape.length / 8.0);
		for (int i : shape) {
			t[i] = (1 - mix) * t[i] + mix * (meanT + ROUND_DEPTH * (lit[i] - mean) / sd);
		}
	}

	/** Light per shape: on each face, sweep along the light direction that runs longest along the shape. */
	private static void perFace(int[] shape, int[] faceKey, double[] fx, double[] fy, double[] t) {
		Map<Integer, List<Integer>> faces = new LinkedHashMap<>();
		for (int i : shape) {
			faces.computeIfAbsent(faceKey[i], key -> new ArrayList<>()).add(i);
		}
		for (List<Integer> cellsOfFace : faces.values()) {
			double best = -1e9;
			int turn = 0;
			double low = 0;
			double extent = 0;
			for (int a = 0; a < TURNS.length; a++) {
				double l = 1e9;
				double u = -1e9;
				for (int i : cellsOfFace) {
					double v = fx[i] * TURNS[a][0] + fy[i] * TURNS[a][1];
					l = Math.min(l, v);
					u = Math.max(u, v);
				}
				double score = u - l - UPPER_LEFT[a];
				if (score > best) {
					best = score;
					turn = a;
					low = l;
					extent = u - l;
				}
			}
			if (extent > 1e-9) {
				for (int i : cellsOfFace) {
					t[i] += SWEEP * ((fx[i] * TURNS[turn][0] + fy[i] * TURNS[turn][1] - low) / extent - .5) * Math.min(1, extent / 4);
				}
			}
		}
	}

	/** Gives each free cell the shade that costs least, in checkerboard order, until nothing changes. */
	private void tidy(int[] shape, int[] pin, double[] t) {
		for (int pass = 0; pass < PASSES; pass++) {
			boolean moved = false;
			for (int half = 0; half < 2; half++) {
				for (int i : shape) {
					if (pin[i] >= 0 || (list[i] % Cells.WIDTH + list[i] / Cells.WIDTH) % 2 != half) {
						continue;
					}
					int old = out[i];
					int best = old;
					double bestCost = 1e9;
					for (int v = 0; v < DesignShader.SHADES; v++) {
						out[i] = v;
						double e = PULL * (v - t[i]) * (v - t[i]) + cost(i);
						if (e < bestCost - 1e-9) {
							bestCost = e;
							best = v;
						}
					}
					out[i] = best;
					moved |= best != old;
				}
			}
			if (!moved) {
				break;
			}
		}
	}

	private double cost(int i) {
		int v = out[i];
		double e = 0;
		int lower = 0;
		int higher = 0;
		int k = 0;
		for (int dir = 0; dir < 4; dir++) {
			int q = nbr[i * 4 + dir];
			if (q < 0) {
				continue;
			}
			k++;
			int z = Math.abs(out[q] - v);
			if (z == 2) {
				e += STEP;
			} else if (z > 2) {
				e += STEP * 2 * z;
			}
			if (out[q] < v) {
				lower++;
			} else if (out[q] > v) {
				higher++;
			}
		}
		if (k > 2 && (lower == k || higher == k)) {
			e += SPECK;
		}
		for (int a = PieceSurface.UP; a <= PieceSurface.DOWN; a++) {
			for (int b = PieceSurface.LEFT; b <= PieceSurface.RIGHT; b++) {
				int p = nbr[i * 4 + a];
				int q = nbr[i * 4 + b];
				if (p < 0 || q < 0 || out[p] != v || out[q] != v) {
					continue;
				}
				int o = nbr[p * 4 + b];
				if (o >= 0 && out[o] == v) {
					e += FLAT;
				}
			}
		}
		stamp++;
		queue[0] = i;
		mark[i] = stamp;
		int run = 1;
		for (int j = 0; j < run && run < RUN_MAX; j++) {
			for (int dir = 0; dir < 4; dir++) {
				int q = nbr[queue[j] * 4 + dir];
				if (q >= 0 && out[q] == v && mark[q] != stamp) {
					mark[q] = stamp;
					queue[run++] = q;
				}
			}
		}
		return e + RUN * Math.max(0, Math.min(RUN_MAX, run) - RUN_FREE);
	}
}
