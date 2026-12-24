package io.github.mackle449.trimsgalore.pricing;

import io.github.mackle449.trimsgalore.trim.Oklab;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;

/**
 * The Dust Tuner's price: pure and deterministic (same design, count, pigments and tuning = same bill), so the
 * server prices a craft itself and the client previews with the same function. A port of the workbench's
 * {@code plMix3} (price, scheme C) / {@code plPick} (pinned by JUnit fixtures from a node script).
 *
 * <p>Every (material, shade) of the {@link PigmentTable} is a point in OKLab chroma (a, b), ordered by material id
 * ({@code namespace:path} text, as the workbench) then shade; none is dropped. The <b>price</b> of a design shade
 * (scheme C) is a mix of 1-2 points in full OKLab, lightness weighted by {@link DustTuning#mixLightness()}: every single
 * point and every pair whose projection falls strictly inside its segment; those within
 * {@link DustTuning#mixTolerance()} of the best distance stay. {@code pickMixes}
 * then picks one per shade so the design needs as few distinct materials as possible. The bill is
 * {@link DustTuning#materialItems} of each material any pick uses, plus the style's additive, glow ink
 * and one base item (stylish gem) per craft.
 *
 * <p>The price never changes a color: the dust keeps the design's shades, even ones no mix reaches.
 */
public final class DustPricing {
	/** Pick keys equal within this are ties (the workbench's 1e-9). */
	private static final double KEY_EPS = 1e-9;

	private DustPricing() {
	}

	/** Prices {@code count} dusts with the running server's pigments and tuning. */
	public static DustBill price(DustDesign design, int count) {
		return price(design, count, PigmentTable.current(), DustTuning.current());
	}

	/**
	 * Prices {@code count} dusts.
	 *
	 * @throws IllegalArgumentException if {@code count} is outside 1 to {@link DustTuning#maxCount()}
	 * @throws IllegalStateException    if the table has no pigments
	 */
	public static DustBill price(DustDesign design, int count, PigmentTable table, DustTuning tuning) {
		if (count < 1 || count > tuning.maxCount()) {
			throw new IllegalArgumentException("count must be 1 to " + tuning.maxCount() + ", got " + count);
		}
		Points points = new Points(table);
		if (points.size == 0) {
			throw new IllegalStateException("No pigments are loaded");
		}
		List<List<Cand>> perShade = new ArrayList<>(design.shades().size());
		for (int argb : design.shades()) {
			perShade.add(priceCandidates(points, Oklab.fromArgb(argb), tuning));
		}
		List<Cand> picks = pickMixes(perShade, points.materials.size());

		boolean[] used = new boolean[points.materials.size()];
		List<Map<Identifier, Double>> fractions = new ArrayList<>();
		for (Cand pick : picks) {
			Map<Identifier, Double> fraction = new TreeMap<>();
			for (int k = 0; k < pick.pts.length; k++) {
				fraction.merge(points.materials.get(points.material[pick.pts[k]]), pick.w[k], Double::sum);
			}
			fractions.add(fraction);
			for (int m : pick.mats) {
				used[m] = true;
			}
		}
		Map<Identifier, Integer> items = new TreeMap<>();
		for (int m = 0; m < used.length; m++) {
			if (used[m]) {
				items.put(points.materials.get(m), tuning.materialItems(count));
			}
		}
		return new DustBill(items,
			design.style().isPresent() ? tuning.additiveItems(count) : 0,
			design.glow() ? tuning.glowCount() * count : 0,
			tuning.baseCount(),
			fractions);
	}

	/** The table's points, material id then shade; {@code material[i]} indexes {@code materials}. */
	private static final class Points {
		final List<Identifier> materials = new ArrayList<>();
		final double[] l;
		final double[] a;
		final double[] b;
		final int[] material;
		final int size;

		Points(PigmentTable table) {
			List<Pigment> sorted = new ArrayList<>(table.pigments().values());
			sorted.sort(Comparator.comparing(p -> p.material().toString())); // namespace:path, like the workbench
			size = sorted.size() * Pigment.SHADES;
			l = new double[size];
			a = new double[size];
			b = new double[size];
			material = new int[size];
			int n = 0;
			for (Pigment pigment : sorted) {
				int m = materials.size();
				materials.add(pigment.material());
				for (Pigment.Lab lab : pigment.shades()) {
					l[n] = lab.l();
					a[n] = lab.a();
					b[n] = lab.b();
					material[n] = m;
					n++;
				}
			}
		}
	}

	/** A mix of 1-2 points: its distance to the target, the point weights and the distinct materials it uses. */
	private static final class Cand {
		final double d;
		final int[] pts;
		final double[] w;
		final int[] mats;

		Cand(Points p, double d, int[] pts, double[] w) {
			this.d = d;
			this.pts = pts;
			this.w = w;
			mats = Arrays.stream(pts).map(i -> p.material[i]).distinct().sorted().toArray();
		}
	}

	/**
	 * The price's candidates (scheme C "mix + lightness"): singles and pairs (projection strictly inside) in full OKLab
	 * with lightness scaled by sqrt({@link DustTuning#mixLightness()}), no triples, within the tolerance of the best.
	 * {@code Cand.d} is the distance in that space.
	 */
	private static List<Cand> priceCandidates(Points p, double[] lab, DustTuning tuning) {
		int n = p.size;
		double w = Math.sqrt(tuning.mixLightness());
		double[] vl = new double[n];
		for (int i = 0; i < n; i++) {
			vl[i] = p.l[i] * w;
		}
		double tl = lab[0] * w;
		double ta = lab[1];
		double tb = lab[2];
		List<Cand> all = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			all.add(new Cand(p, Math.sqrt(sq(tl - vl[i]) + sq(ta - p.a[i]) + sq(tb - p.b[i])), new int[] {i}, new double[] {1}));
		}
		if (tuning.maxPigments() >= 2) {
			for (int i = 0; i < n; i++) {
				for (int j = i + 1; j < n; j++) {
					double el = vl[j] - vl[i];
					double ea = p.a[j] - p.a[i];
					double eb = p.b[j] - p.b[i];
					double l2 = el * el + ea * ea + eb * eb;
					if (l2 < 1e-12) {
						continue;
					}
					double u = ((tl - vl[i]) * el + (ta - p.a[i]) * ea + (tb - p.b[i]) * eb) / l2;
					if (u <= 0 || u >= 1) {
						continue;
					}
					double d = Math.sqrt(sq(tl - (vl[i] + u * el)) + sq(ta - (p.a[i] + u * ea)) + sq(tb - (p.b[i] + u * eb)));
					all.add(new Cand(p, d, new int[] {i, j}, new double[] {1 - u, u}));
				}
			}
		}
		return withinTolerance(all, tuning);
	}

	private static double sq(double x) {
		return x * x;
	}

	private static List<Cand> withinTolerance(List<Cand> all, DustTuning tuning) {
		double best = Double.POSITIVE_INFINITY;
		for (Cand c : all) {
			best = Math.min(best, c.d);
		}
		double limit = best + tuning.mixTolerance();
		List<Cand> kept = new ArrayList<>();
		for (Cand c : all) {
			if (c.d <= limit) {
				kept.add(c);
			}
		}
		return kept;
	}

	/**
	 * One candidate per shade. Pass 1 counts, per material, the shades with any candidate using it. Pass 2 walks the
	 * shades in order taking the candidate with the smallest key (materials not yet used, materials, minus the summed
	 * counts of its materials, distance); keys equal within 1e-9 tie and the earlier candidate stays.
	 */
	private static List<Cand> pickMixes(List<List<Cand>> perShade, int materialCount) {
		int[] freq = new int[materialCount];
		for (List<Cand> cands : perShade) {
			boolean[] seen = new boolean[materialCount];
			for (Cand c : cands) {
				for (int m : c.mats) {
					seen[m] = true;
				}
			}
			for (int m = 0; m < materialCount; m++) {
				if (seen[m]) {
					freq[m]++;
				}
			}
		}
		boolean[] used = new boolean[materialCount];
		List<Cand> picks = new ArrayList<>(perShade.size());
		for (List<Cand> cands : perShade) {
			Cand pick = null;
			double[] key = null;
			for (Cand c : cands) {
				int fresh = 0;
				int shared = 0;
				for (int m : c.mats) {
					fresh += used[m] ? 0 : 1;
					shared += freq[m];
				}
				double[] k = {fresh, c.mats.length, -shared, c.d};
				int j = -1;
				if (key != null) {
					for (int i = 0; i < k.length; i++) {
						if (Math.abs(k[i] - key[i]) > KEY_EPS) {
							j = i;
							break;
						}
					}
				}
				if (key == null || j >= 0 && k[j] < key[j]) {
					pick = c;
					key = k;
				}
			}
			for (int m : pick.mats) {
				used[m] = true;
			}
			picks.add(pick);
		}
		return picks;
	}
}
