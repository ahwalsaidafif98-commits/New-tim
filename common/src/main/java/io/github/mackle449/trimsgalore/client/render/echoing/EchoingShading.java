package io.github.mackle449.trimsgalore.client.render.echoing;

import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver;
import io.github.mackle449.trimsgalore.client.render.lava.LavaShading;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.HashMap;
import java.util.Map;

/**
 * The Echoing colors of one trim texel (pure; ported from the workbench {@code sculkColor}), split into two passes:
 * <pre>
 *   C    = shadeAt(palette, v)                  v = fractional sculk index (EchoingAnimation), OKLab between shades
 *   g    = clamp01((2 - v) / 1.5)               specks glow
 *   b    = bloom field 0..1 (EchoBlooms)
 *   H    = b > 0.75 ? tintHi(palette[0], 0.95) : shadeAt(palette, max(0, v - 5b))
 *   look = C * (tf + (1 - tf) * g) * (1 - b) + H * b      tf = world light 0..1 (the workbench formula)
 * </pre>
 * The lit base pass draws {@code C} and takes world light ({@code C * tf}); a full-bright translucent overlay draws
 * color {@code O} at alpha {@code a} over it. With {@code a = g + b - g b} and {@code O = (C g (1 - b) + H b) / a},
 * {@code C tf (1 - a) + O a} is exactly the look above (no bloom: {@code a = g}, {@code O = C}).
 */
public final class EchoingShading {
	/** Specks: index below this glows... */
	public static final double GLOW_INDEX = 2.0;
	/** ...fully below {@code GLOW_INDEX - GLOW_SPAN} (index 0.5). */
	public static final double GLOW_SPAN = 1.5;
	/** Bloom strength above which the bloom color is the near-white tint of shade 0. */
	public static final double HOT_THRESHOLD = 0.75;
	/** Near-white tint: OKLab lightness at least this... */
	public static final double HOT_LIGHTNESS = 0.95;
	/** ...keeping this fraction of shade 0's chroma. */
	public static final double HOT_CHROMA = 0.6;
	/** A bloom lifts the texel this many shades toward the lightest per unit of strength. */
	public static final double BLOOM_LIFT = 5.0;
	/** Shade lookup resolution (entries per palette index). */
	public static final int LUT_STEPS = 32;

	private static final Map<TrimPalette, Shades> SHADES = new HashMap<>();
	private static final int SHADES_CACHE_LIMIT = 256;

	private EchoingShading() {
	}

	/** A bloom field over texels; 0 = no bloom. */
	@FunctionalInterface
	public interface Field {
		double at(int x, int y);
	}

	/** A palette's shades at {@link #LUT_STEPS} per index (OKLab between shades) plus its hot tint. */
	public static final class Shades {
		private final int[] lut;
		private final int hot;

		public Shades(TrimPalette palette) {
			lut = new int[(TrimPalette.SIZE - 1) * LUT_STEPS + 1];
			for (int k = 0; k < lut.length; k++) {
				lut[k] = LavaShading.shadeAt(palette, k / (double) LUT_STEPS);
			}
			hot = tintHi(palette.color(0), HOT_LIGHTNESS);
		}

		/** The opaque shade at fractional index {@code v} (clamped to 0..7; integer indices are the palette colors). */
		public int at(double v) {
			return lut[(int) Math.round(Math.clamp(v, 0.0, TrimPalette.SIZE - 1.0) * LUT_STEPS)];
		}

		/** The near-white bloom tint ({@link #tintHi} of shade 0). */
		public int hot() {
			return hot;
		}
	}

	/** The (memoized) shades of a palette. Render thread only. */
	public static synchronized Shades shades(TrimPalette palette) {
		Shades known = SHADES.get(palette);
		if (known == null) {
			if (SHADES.size() >= SHADES_CACHE_LIMIT) {
				SHADES.clear();
			}
			known = new Shades(palette);
			SHADES.put(palette, known);
		}
		return known;
	}

	/** Speck glow for index {@code v}: {@code clamp01((2 - v) / 1.5)}. */
	public static double glow(double v) {
		return Math.clamp((GLOW_INDEX - v) / GLOW_SPAN, 0.0, 1.0);
	}

	/** {@code argb} in OKLab with lightness at least {@code minLightness}, chroma x {@link #HOT_CHROMA}; opaque sRGB. */
	public static int tintHi(int argb, double minLightness) {
		double[] lab = LavaShading.lab(argb);
		double[] rgb = BlendPaletteResolver.oklabToLinear(Math.max(minLightness, lab[0]), lab[1] * HOT_CHROMA, lab[2] * HOT_CHROMA);
		return 0xFF000000 | BlendPaletteResolver.linearToSrgb(Math.clamp(rgb[0], 0.0, 1.0)) << 16
			| BlendPaletteResolver.linearToSrgb(Math.clamp(rgb[1], 0.0, 1.0)) << 8
			| BlendPaletteResolver.linearToSrgb(Math.clamp(rgb[2], 0.0, 1.0));
	}

	/** The lit base color {@code C} (opaque). */
	public static int base(Shades shades, double v) {
		return shades.at(v);
	}

	/** The bloom color {@code H} for strength {@code b > 0}. */
	public static int bloomColor(Shades shades, double v, double b) {
		return bloomColor(shades, v, b, -1);
	}

	/** As above; {@code bloomShade} 0-7 draws every bloom in that palette shade instead (the {@code bloom_color} "palette" option). */
	public static int bloomColor(Shades shades, double v, double b, int bloomShade) {
		if (bloomShade >= 0) {
			return shades.at(bloomShade);
		}
		return b > HOT_THRESHOLD ? shades.hot() : shades.at(Math.max(0, v - BLOOM_LIFT * b));
	}

	/** The full-bright overlay color and alpha ({@code a}, {@code O} above) for index {@code v} and bloom {@code b}. */
	public static int overlay(Shades shades, double v, double b) {
		return overlay(shades, v, b, -1);
	}

	/** As above with the bloom color option ({@link #bloomColor(Shades, double, double, int)}). */
	public static int overlay(Shades shades, double v, double b, int bloomShade) {
		int c = shades.at(v);
		double g = glow(v);
		double bloom = Math.clamp(b, 0.0, 1.0);
		if (bloom <= 0) {
			return alpha(g) << 24 | (c & 0xFFFFFF);
		}
		int h = bloomColor(shades, v, bloom, bloomShade);
		double a = g + bloom - g * bloom;
		double wc = g * (1 - bloom) / a;
		double wh = bloom / a;
		int rgb = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			rgb |= Math.clamp(Math.round(((c >> shift) & 0xFF) * wc + ((h >> shift) & 0xFF) * wh), 0, 255) << shift;
		}
		return alpha(a) << 24 | rgb;
	}

	/** The workbench look (RGB 0..255 per channel, unrounded) at world light {@code tf}: what the two passes add up to. */
	public static double[] look(Shades shades, double v, double b, double tf) {
		int c = shades.at(v);
		double k = tf + (1 - tf) * glow(v);
		double bloom = Math.clamp(b, 0.0, 1.0);
		int h = bloom > 0 ? bloomColor(shades, v, bloom) : 0;
		double[] out = new double[3];
		for (int j = 0; j < 3; j++) {
			int shift = 16 - 8 * j;
			double body = ((c >> shift) & 0xFF) * k;
			out[j] = bloom <= 0 ? body : body * (1 - bloom) + ((h >> shift) & 0xFF) * bloom;
		}
		return out;
	}

	private static int alpha(double a) {
		return Math.clamp(Math.round(a * 255), 0, 255);
	}

	/**
	 * The blooms alone (the shader-pack pass): trim texels the field reaches take the bloom color at alpha = bloom
	 * strength (scaled by the trim alpha), so the pass fades with the bloom; specks and the base are left out.
	 */
	public static int[] paintBloomGlow(int[] trimAlpha, int width, int height, Shades shades, EchoingAnimation animation, int frame,
		Field field, int bloomShade) {
		int[] out = new int[trimAlpha.length];
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int i = y * width + x;
				if (trimAlpha[i] == 0) {
					continue;
				}
				double b = Math.clamp(field.at(x, y), 0.0, 1.0);
				int a = alpha(b) * trimAlpha[i] / 255;
				if (a > 0) {
					out[i] = a << 24 | (bloomColor(shades, animation.index(frame, x, y), b, bloomShade) & 0xFFFFFF);
				}
			}
		}
		return out;
	}

	/** The lit base frame: trim texels (alpha != 0) take {@link #base} with their alpha; others are transparent. */
	public static int[] paintBase(int[] trimAlpha, int width, int height, Shades shades, EchoingAnimation animation, int frame) {
		int[] out = new int[trimAlpha.length];
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int i = y * width + x;
				if (trimAlpha[i] != 0) {
					out[i] = trimAlpha[i] << 24 | (base(shades, animation.index(frame, x, y)) & 0xFFFFFF);
				}
			}
		}
		return out;
	}

	/**
	 * The overlay frame: trim texels take {@link #overlay} (alpha scaled by the trim alpha); others are transparent.
	 * {@code field} null = no bloom (the specks only: the shared, cached frame).
	 */
	public static int[] paintOverlay(int[] trimAlpha, int width, int height, Shades shades, EchoingAnimation animation, int frame,
		Field field) {
		return paintOverlay(trimAlpha, width, height, shades, animation, frame, field, -1);
	}

	/** As above with the bloom color option ({@link #bloomColor(Shades, double, double, int)}). */
	public static int[] paintOverlay(int[] trimAlpha, int width, int height, Shades shades, EchoingAnimation animation, int frame,
		Field field, int bloomShade) {
		int[] out = new int[trimAlpha.length];
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int i = y * width + x;
				if (trimAlpha[i] != 0) {
					int o = overlay(shades, animation.index(frame, x, y), field == null ? 0 : field.at(x, y), bloomShade);
					int a = (o >>> 24) * trimAlpha[i] / 255;
					out[i] = a << 24 | (o & 0xFFFFFF);
				}
			}
		}
		return out;
	}
}
