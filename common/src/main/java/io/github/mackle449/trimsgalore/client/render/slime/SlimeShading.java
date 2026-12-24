package io.github.mackle449.trimsgalore.client.render.slime;

import io.github.mackle449.trimsgalore.client.render.BodyMap;
import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver;
import io.github.mackle449.trimsgalore.client.render.DustIconMapper;
import io.github.mackle449.trimsgalore.client.render.lava.LavaShading;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.HashMap;
import java.util.Map;

/**
 * Slime's colors (pure; ported from the workbench {@code slimeColor}, {@code SL_SHAPE}). A texel's phase is
 * {@code fract(bodyY / band - t / period)}; its color is the palette (OKLab between shades) at
 * {@code shape(phase) * 7 * (1 - mix) + own * mix}. With {@code trim_brightness} k above 0 that color's OKLab lightness
 * becomes {@code L * (1 - k) + RB_L[own] * k}, so the trim's own shading shows on any palette (special Slime: the
 * rainbow preset, saw, mix 0, k 1). Time advances one step per tick: {@code period} steps per period ({@link #step}),
 * the cache's frames.
 */
public final class SlimeShading {
	/** OKLab lightness per own shade that {@code trim_brightness} blends toward (the workbench {@code RB_L}). */
	public static final double[] RB_L = {0.93, 0.84, 0.75, 0.65, 0.56, 0.47, 0.38, 0.29};

	private SlimeShading() {
	}

	/** The step of {@code timeTicks}: {@code round(t) mod period} (one per tick; the workbench does the same). */
	public static int step(double timeTicks, int periodTicks) {
		return (int) Math.floorMod(Math.round(timeTicks), (long) periodTicks);
	}

	/** Position in the band cycle, 0..1 (wraps seamlessly), for a body height and a time phase (0..1 of a period). */
	public static double phase(double bodyY, float bandPx, double timePhase) {
		return phase(bodyY, bandPx, timePhase, StyleEffect.Slime.Direction.DOWN);
	}

	/**
	 * As {@link #phase(double, float, double)}; {@code up} flips the sign of the time term
	 * ({@code bodyY / band + t / period}), so the wave travels up the body instead of down.
	 */
	public static double phase(double bodyY, float bandPx, double timePhase, StyleEffect.Slime.Direction direction) {
		double p = bodyY / bandPx + (direction == StyleEffect.Slime.Direction.UP ? timePhase : -timePhase);
		return p - Math.floor(p);
	}

	/** The (continuous) shade index 0..7 a texel takes: the wave over the palette mixed with its own shade. */
	public static double shadeIndex(StyleEffect.Slime.Shape shape, double phase, double ownShade, float mix) {
		return shape.at(phase) * (TrimPalette.SIZE - 1) * (1 - mix) + ownShade * mix;
	}

	/** An opaque Slime texel at a band phase (0..1) for its own shade. */
	public static int colorAtPhase(TrimPalette palette, int ownShade, double phase, StyleEffect.Slime effect) {
		int c = LavaShading.shadeAt(palette, shadeIndex(effect.shape(), phase, ownShade, effect.mix()));
		float k = effect.trimBrightness();
		if (k <= 0) {
			return c;
		}
		double[] q = LavaShading.lab(c);
		double[] rgb = BlendPaletteResolver.oklabToLinear(q[0] * (1 - k) + RB_L[ownShade] * k, q[1], q[2]);
		return 0xFF000000 | BlendPaletteResolver.linearToSrgb(rgb[0]) << 16
			| BlendPaletteResolver.linearToSrgb(rgb[1]) << 8 | BlendPaletteResolver.linearToSrgb(rgb[2]);
	}

	/** An opaque Slime texel. */
	public static int color(TrimPalette palette, int ownShade, double bodyY, StyleEffect.Slime effect, double timePhase) {
		return colorAtPhase(palette, ownShade, phase(bodyY, effect.bandPx(), timePhase, effect.direction()), effect);
	}

	/** Each texel's own shade 0..7 of a trim texture: the nearest of {@code basePalette} (-1 where alpha is 0). */
	public static int[] trimShades(int[] argb, int[] basePalette) {
		int[] out = new int[argb.length];
		for (int i = 0; i < out.length; i++) {
			out[i] = (argb[i] >>> 24) == 0 ? -1 : nearest(argb[i], basePalette);
		}
		return out;
	}

	/** Each texel's own shade of the dust icon (luminance ranks, {@link DustIconMapper}); -1 where alpha is 0. */
	public static int[] dustShades(int[] argb) {
		Map<Integer, Integer> indices = DustIconMapper.shadeIndices(argb);
		int[] out = new int[argb.length];
		for (int i = 0; i < out.length; i++) {
			out[i] = (argb[i] >>> 24) == 0 ? -1 : indices.get(argb[i] & 0xFFFFFF);
		}
		return out;
	}

	/**
	 * The Slime frame: {@code alpha} is the base's ARGB (alpha says which texels are trim), {@code shades} each texel's
	 * own shade; special trims pass the preset palette and settings. {@code step} is the tick step 0..period-1
	 * ({@link #step}).
	 */
	public static int[] paint(int[] alpha, int[] shades, int width, int height, TrimPalette palette, StyleEffect.Slime effect, int step) {
		double timePhase = step / (double) Math.max(1, effect.periodTicks());
		int[] out = new int[alpha.length];
		// A texel's color depends only on its own shade and body height: each pair is computed once per frame.
		@SuppressWarnings("unchecked")
		Map<Double, Integer>[] colors = new Map[256]; // by own shade: an index into a base palette
		for (int i = 0; i < out.length; i++) {
			int a = alpha[i] >>> 24;
			if (a == 0 || shades[i] < 0) {
				out[i] = alpha[i];
				continue;
			}
			int own = shades[i];
			double bodyY = BodyMap.bodyY(i % width, i / width, width);
			if (colors[own] == null) {
				colors[own] = new HashMap<>();
			}
			int c = colors[own].computeIfAbsent(bodyY, y -> color(palette, own, y, effect, timePhase));
			out[i] = a << 24 | (c & 0xFFFFFF); // the base's alpha is kept
		}
		return out;
	}

	private static int nearest(int argb, int[] palette) {
		int best = 0;
		long bestDistance = Long.MAX_VALUE;
		for (int k = 0; k < palette.length; k++) {
			int dr = ((argb >> 16) & 0xFF) - ((palette[k] >> 16) & 0xFF);
			int dg = ((argb >> 8) & 0xFF) - ((palette[k] >> 8) & 0xFF);
			int db = (argb & 0xFF) - (palette[k] & 0xFF);
			long d = (long) dr * dr + (long) dg * dg + (long) db * db;
			if (d < bestDistance) {
				bestDistance = d;
				best = k;
			}
		}
		return best;
	}
}
