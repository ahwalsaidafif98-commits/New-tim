package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Pulsing timeline (pure), ported from the workbench's {@code advPal} / {@code advColorPal} / {@code rampFor}:
 * with color stops (mode "colors"), at any moment the whole trim is one color fading to the next. Each stop's color
 * gets an 8-shade ramp shaped like the vanilla material nearest in hue ({@code rampFor}, never lapis: its shade
 * steps are irregular), the two ramps mix in OKLab, and the brightness curve slides the result toward its darkest
 * shade. The ramps copy the vanilla material palettes handed in (the game's own copies).
 *
 * <p>{@link #timeline} is the general form (Dust Tuner step 3) for any Pulsing effect's timeline; special Pulsing is
 * one such effect ({@link SpecialPresets#specialPulsing}).
 */
public final class RainbowPulse {
	/** Below this OKLab chroma a color counts as gray ({@code GRAY_C}). */
	private static final double GRAY_C = 0.035;
	/** Never a template for generated ramps (workbench {@code VR}): lapis' shade steps are irregular. */
	static final String EXCLUDED_TEMPLATE = "lapis";

	/** A vanilla material's palette as OKLab L/C/h per shade, with shade 2's values ({@code VR}). */
	private record MaterialRamp(String name, double[][] lch, double l2, double c2, double h2) {
	}

	private final List<MaterialRamp> ramps;
	private final Map<Integer, int[]> rampCache = new HashMap<>();

	/**
	 * @param names the vanilla materials' names, in the workbench's order (lapis is skipped as a template)
	 * @param materials their palettes, same order (at least one besides lapis)
	 */
	public RainbowPulse(List<String> names, List<TrimPalette> materials) {
		if (names.size() != materials.size()) {
			throw new IllegalArgumentException("one name per palette");
		}
		List<MaterialRamp> out = new java.util.ArrayList<>();
		for (int m = 0; m < materials.size(); m++) {
			if (EXCLUDED_TEMPLATE.equals(names.get(m))) {
				continue;
			}
			TrimPalette p = materials.get(m);
			double[][] lch = new double[TrimPalette.SIZE][];
			for (int i = 0; i < lch.length; i++) {
				double[] q = SpecialPresets.oklab(p.color(i));
				lch[i] = new double[] {q[0], Math.hypot(q[1], q[2]), Math.atan2(q[2], q[1])};
			}
			out.add(new MaterialRamp(names.get(m), lch, lch[2][0], lch[2][1], lch[2][2]));
		}
		if (out.isEmpty()) {
			throw new IllegalArgumentException("need at least one template material palette");
		}
		this.ramps = List.copyOf(out);
	}

	/** The standard brightness curve ({@code ADV_BASE.pts}): as is at 0, darkest halfway. */
	private static final double[][] STANDARD_CURVE = {{0, 0}, {0.5, -1}};

	/**
	 * The workbench's {@code advPal(pal, t, A)} for {@code effect}'s timeline: u = the loop fraction of {@code timeTicks};
	 * mode fade with stops = the stops' ramps mixed in OKLab ({@code colorFade}), else the palette; then the brightness
	 * curve ({@code curve} points, or the standard cosine; smooth or linear) slides it: hold = {@code depth} shades
	 * toward shade 7, loop = round all 8 shades.
	 */
	public TrimPalette timeline(TrimPalette palette, double timeTicks, StyleEffect.Pulsing effect) {
		double u = ((timeTicks / effect.periodTicks()) % 1 + 1) % 1;
		return TrimPalette.of(slideAt(colorsAt(palette, u, effect), u, effect));
	}

	/** {@code advColorPal}: at loop fraction {@code u}, the stops' ramps mixed (mode fade with stops), else the palette. */
	public int[] colorsAt(TrimPalette palette, double u, StyleEffect.Pulsing effect) {
		int[] colors = new int[TrimPalette.SIZE];
		if (effect.fadesColors()) {
			double[][] stops = effect.stops().stream().map(s -> new double[] {s.u(), s.shade()}).toArray(double[][]::new);
			Segment s = segment(stops, u, effect.colorFade());
			List<StyleEffect.Pulsing.Stop> list = effect.stops();
			int[] ra = stopRamp(palette, list.get(indexOf(stops, s.a())));
			int[] rb = stopRamp(palette, list.get(indexOf(stops, s.b())));
			for (int i = 0; i < colors.length; i++) {
				colors[i] = s.f() > 0 ? mixOk(ra[i], rb[i], s.f()) : ra[i];
			}
		} else {
			for (int i = 0; i < colors.length; i++) {
				colors[i] = palette.color(i);
			}
		}
		return colors;
	}

	private static int indexOf(double[][] list, double[] ref) {
		for (int i = 0; i < list.length; i++) {
			if (list[i] == ref) {
				return i;
			}
		}
		throw new IllegalStateException("segment point not in list");
	}

	/** {@code stopRamp}: the stop's palette shade as a generated ramp, then its own contrast / brightness ({@link #rampAdj}). */
	public int[] stopRamp(TrimPalette palette, StyleEffect.Pulsing.Stop stop) {
		return rampAdj(rampFor(palette.color(stop.shade())), stop.con(), stop.bri());
	}

	/** Brightness change per brightness step (OKLab L, workbench {@code rampAdj}). */
	private static final double BRI_STEP = 0.03;
	/** Contrast factor per contrast step. */
	private static final double CON_STEP = 1.05;

	/**
	 * {@code rampAdj(r, con, bri)}: 0 / 0 returns {@code ramp}; else in OKLab each shade's L becomes
	 * {@code mean + (L - mean) * 1.05^con + 0.03 * bri} (mean over the shades, clamped to 0..1), a and b unchanged.
	 */
	public static int[] rampAdj(int[] ramp, int con, int bri) {
		if (con == 0 && bri == 0) {
			return ramp;
		}
		double[][] q = new double[ramp.length][];
		double mean = 0;
		for (int i = 0; i < ramp.length; i++) {
			q[i] = SpecialPresets.oklab(ramp[i]);
			mean += q[i][0];
		}
		mean /= ramp.length;
		double f = Math.pow(CON_STEP, con);
		int[] out = new int[ramp.length];
		for (int i = 0; i < out.length; i++) {
			double l = Math.clamp(mean + (q[i][0] - mean) * f + BRI_STEP * bri, 0.0, 1.0);
			out[i] = SpecialPresets.fromOklab(l, q[i][1], q[i][2]);
		}
		return out;
	}

	/** {@code advCurve}: the brightness curve at {@code u} (the effect's points, or the standard cosine): -1..0. */
	public static double curveAt(double u, StyleEffect.Pulsing effect) {
		double[][] points = effect.curve().isEmpty() ? STANDARD_CURVE
			: effect.curve().stream().map(p -> new double[] {p.u(), p.value()}).toArray(double[][]::new);
		Segment c = segment(points, u, effect.smooth() ? StyleEffect.Pulsing.Interp.SMOOTH : StyleEffect.Pulsing.Interp.LINEAR);
		return c.a()[1] + (c.b()[1] - c.a()[1]) * c.f();
	}

	/** {@code advSlide}: {@code colors} slid by the curve at {@code u} (hold: depth shades toward 7; loop: round all 8). */
	public static int[] slideAt(int[] colors, double u, StyleEffect.Pulsing effect) {
		double v = curveAt(u, effect);
		return effect.loop() ? wrap(colors, -v * TrimPalette.SIZE) : slide(colors, -v * effect.depth());
	}

	/** {@code wrapPal}: shade i shows the palette at (i + s) mod 8, OKLab between neighbours (wrapping 7 -> 0). */
	static int[] wrap(int[] palette, double s) {
		int[] out = new int[palette.length];
		for (int i = 0; i < out.length; i++) {
			double x = ((i + s) % TrimPalette.SIZE + TrimPalette.SIZE) % TrimPalette.SIZE;
			int lo = (int) Math.floor(x);
			out[i] = mixOk(palette[lo], palette[(lo + 1) % TrimPalette.SIZE], x - lo);
		}
		return out;
	}

	/** The two points around {@code u} and the eased fraction between them ({@code advSeg}, wrapping past the last). */
	record Segment(double[] a, double[] b, double f) {
	}

	static Segment segment(double[][] list, double u, StyleEffect.Pulsing.Interp mode) {
		int n = list.length;
		if (n == 1) {
			return new Segment(list[0], list[0], 0);
		}
		int i = -1;
		for (int k = 0; k < n; k++) {
			if (list[k][0] <= u) {
				i = k;
			}
		}
		double[] a;
		double[] b;
		double x0;
		double x1;
		if (i < 0) {
			a = list[n - 1];
			b = list[0];
			x0 = a[0] - 1;
			x1 = b[0];
		} else {
			a = list[i];
			b = list[(i + 1) % n];
			x0 = a[0];
			x1 = i == n - 1 ? b[0] + 1 : b[0];
		}
		double f = x1 > x0 ? (u - x0) / (x1 - x0) : 0;
		return new Segment(a, b, mode.ease(f));
	}

	/**
	 * {@code rampFor}: an 8-shade ramp for {@code color} shaped like the vanilla material nearest in hue (near-grays:
	 * the nearest gray material by lightness), the color at its shade 2. Memoized.
	 */
	int[] rampFor(int color) {
		return rampCache.computeIfAbsent(color & 0xFFFFFF, c -> {
			double[] q = SpecialPresets.oklab(c);
			double l = q[0];
			double chroma = Math.hypot(q[1], q[2]);
			double h = Math.atan2(q[2], q[1]);
			MaterialRamp best = template(c);
			int[] out = new int[TrimPalette.SIZE];
			for (int i = 0; i < out.length; i++) {
				double[] s = best.lch()[i];
				double ll = Math.clamp(l + s[0] - best.l2(), 0.0, 1.0);
				double cc = best.c2() > 1e-3 ? chroma * s[1] / best.c2() : s[1];
				double hh = h + (s[2] - best.h2());
				out[i] = SpecialPresets.fromOklab(ll, cc * Math.cos(hh), cc * Math.sin(hh));
			}
			return out;
		});
	}

	/** The material whose shape {@link #rampFor} copies for {@code color}: nearest hue (gray: nearest lightness), never lapis. */
	String templateFor(int color) {
		return template(color & 0xFFFFFF).name();
	}

	private MaterialRamp template(int color) {
		double[] q = SpecialPresets.oklab(color);
		double l = q[0];
		double chroma = Math.hypot(q[1], q[2]);
		double h = Math.atan2(q[2], q[1]);
		MaterialRamp best = ramps.get(0);
		double bestD = 1e9;
		for (MaterialRamp v : ramps) {
			boolean gray = v.c2() < GRAY_C;
			double d = chroma < GRAY_C
				? (gray ? Math.abs(v.l2() - l) : 1e9)
				: (gray ? 1e9 : Math.abs(Math.atan2(Math.sin(h - v.h2()), Math.cos(h - v.h2()))));
			if (d < bestD) {
				bestD = d;
				best = v;
			}
		}
		return best;
	}

	/** {@code slidePal} with no floor: shade i shows the palette at i + s ({@code s <= 0}: unchanged). */
	static int[] slide(int[] palette, double s) {
		if (s <= 0) {
			return palette;
		}
		int[] out = new int[palette.length];
		for (int i = 0; i < out.length; i++) {
			out[i] = shadeAt(palette, i + s);
		}
		return out;
	}

	/** The workbench {@code shadeAt}: the color at a fractional index (clamped to 0..7), OKLab between neighbours. */
	static int shadeAt(int[] palette, double x) {
		x = Math.min(7, Math.max(0, x));
		int lo = (int) Math.floor(x);
		int hi = Math.min(7, lo + 1);
		double f = x - lo;
		if (f < 1e-3) {
			return palette[lo];
		}
		double[] a = SpecialPresets.oklab(palette[lo]);
		double[] b = SpecialPresets.oklab(palette[hi]);
		return SpecialPresets.fromOklab(a[0] * (1 - f) + b[0] * f, a[1] * (1 - f) + b[1] * f, a[2] * (1 - f) + b[2] * f);
	}

	/** {@code mixOk}: {@code a} to {@code b} by {@code f} in OKLab (exact ends). */
	static int mixOk(int a, int b, double f) {
		if (f <= 0) {
			return a;
		}
		if (f >= 1) {
			return b;
		}
		double[] qa = SpecialPresets.oklab(a);
		double[] qb = SpecialPresets.oklab(b);
		return SpecialPresets.fromOklab(qa[0] + (qb[0] - qa[0]) * f, qa[1] + (qb[1] - qa[1]) * f, qa[2] + (qb[2] - qa[2]) * f);
	}
}
