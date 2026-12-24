package io.github.mackle449.trimsgalore.client.render.lava;

import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;

/**
 * The magmatic and gateway recolor of one trim pixel, from the texture's field value {@code v} in [0, 1] (pure; OKLab
 * like the dust blend; the workbench {@code trimColor}, magmatic and gateway lines). Palette shades only, no hot spot:
 * <pre>
 *   rgb = shadeAt(palette, light + (1 - v) * (dark - light))        fractional index, interpolated in OKLab
 * </pre>
 * {@link Range}: Magmatic 0 to 5, Gateway (any animated_texture) 0 to 7, special Magmatic 0 to 7. Light above dark
 * inverts the swirl. The output is opaque RGB; the caller keeps the base texture alpha.
 */
public final class LavaShading {
	private LavaShading() {
	}

	/**
	 * The palette span the field covers: the shade of the brightest texels ({@code light}) and of the darkest
	 * ({@code dark}), each 0..7, in either order.
	 */
	public record Range(float light, float dark) {
		/** Standard Magmatic: lightest shade 0, darkest 5 (never quite the darkest). */
		public static final Range MAGMATIC = new Range(0f, 5f);
		/** The whole palette: standard Gateway, special Magmatic. */
		public static final Range FULL = new Range(0f, 7f);

		public Range {
			if (!(light >= 0 && light <= 7 && dark >= 0 && dark <= 7)) {
				throw new IllegalArgumentException("light and dark must be in [0, 7], got " + light + ", " + dark);
			}
		}

		/**
		 * The range an animated effect's own shades give: standard Magmatic ({@code 0, 5}) is {@link #MAGMATIC}, standard
		 * Gateway ({@code 0, 7}) is {@link #FULL}; lightest above darkest inverts the swirl.
		 */
		public static Range of(StyleEffect.Animated effect) {
			return new Range(effect.lightestShade(), effect.darkestShade());
		}
	}

	/** The fractional palette index for field value {@code v}: {@code light} at v = 1, {@code dark} at v = 0. */
	public static double shadeIndex(double v, Range range) {
		return range.light() + (1 - Math.clamp(v, 0.0, 1.0)) * (range.dark() - range.light());
	}

	/**
	 * The palette color at a fractional index, interpolated in OKLab (opaque); clamps to the palette. A fraction under
	 * 0.001 takes the lower shade as is (the workbench {@code shadeAt}).
	 */
	public static int shadeAt(TrimPalette palette, double index) {
		double i = Math.clamp(index, 0.0, TrimPalette.SIZE - 1.0);
		int lo = (int) Math.floor(i);
		int hi = Math.min(lo + 1, TrimPalette.SIZE - 1);
		double f = i - lo;
		if (f < 1e-3) {
			return opaque(palette.color(lo));
		}
		return fromLab(mix(lab(palette.color(lo)), lab(palette.color(hi)), f));
	}

	/** OKLab {L, a, b} of an ARGB color (alpha ignored). */
	public static double[] lab(int argb) {
		return BlendPaletteResolver.linearToOklab(
			BlendPaletteResolver.srgbToLinear((argb >> 16) & 0xFF),
			BlendPaletteResolver.srgbToLinear((argb >> 8) & 0xFF),
			BlendPaletteResolver.srgbToLinear(argb & 0xFF));
	}

	private static double[] mix(double[] a, double[] b, double t) {
		return new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
	}

	private static int fromLab(double[] lab) {
		double[] rgb = BlendPaletteResolver.oklabToLinear(lab[0], lab[1], lab[2]);
		return 0xFF000000 | BlendPaletteResolver.linearToSrgb(rgb[0]) << 16
			| BlendPaletteResolver.linearToSrgb(rgb[1]) << 8 | BlendPaletteResolver.linearToSrgb(rgb[2]);
	}

	private static int opaque(int argb) {
		return argb | 0xFF000000;
	}

	/**
	 * Recolors a base texture frame: trim pixels (alpha != 0) get {@link #shade} from the field with the base alpha kept;
	 * everything else is copied unchanged. {@code base} and the result are row-major ARGB.
	 */
	public static int[] recolor(int[] base, int width, int height, TrimPalette palette, Range range, LavaAnimation animation, int frame) {
		int[] out = new int[base.length];
		// The animation tiles, so each of its texels is shaded once however often the base repeats it (0 = not yet: a
		// shade is opaque).
		int tileWidth = animation.width();
		int tileHeight = animation.height();
		int[] tile = new int[tileWidth * tileHeight];
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int i = y * width + x;
				int argb = base[i];
				int alpha = argb >>> 24;
				if (alpha == 0) {
					out[i] = argb;
					continue;
				}
				int t = (y % tileHeight) * tileWidth + x % tileWidth;
				if (tile[t] == 0) {
					tile[t] = shade(palette, animation.value(frame, x, y), range);
				}
				out[i] = (alpha << 24) | (tile[t] & 0xFFFFFF);
			}
		}
		return out;
	}

	/** Source values up to this are cold: the shader-pack pass gives them only {@link #COLD_GLOW}. */
	public static final float HOT_FROM = 0.1f;
	/** Source values from this on are fully hot (user, 2026-11-29: a wide eased ramp, so cold and hot blend softly). */
	public static final float HOT_FULL = 0.55f;

	/** How hot field value {@code v} is, 0..1: eased (smoothstep) from {@link #HOT_FROM} to {@link #HOT_FULL}. */
	public static float hotness(float v) {
		float t = Math.clamp((v - HOT_FROM) / (HOT_FULL - HOT_FROM), 0f, 1f);
		return t * t * (3f - 2f * t);
	}

	/** Shader-pack glow of a fully cold trim pixel, 0..1; hot spots rise from it to 1 (user, 2026-11-29: all of Magmatic lights up). */
	public static final float COLD_GLOW = 0.4f;

	/** How strongly field value {@code v} glows under a shader pack: {@link #COLD_GLOW}, rising to 1 with {@link #hotness}. */
	public static float glow(float v) {
		return COLD_GLOW + (1f - COLD_GLOW) * hotness(v);
	}

	/**
	 * The shader-pack glow mask of a recolored frame ({@link #recolor} of the same animation frame): its colors, with each
	 * trim pixel's alpha scaled by the {@link #glow} of its source value; everything else is fully transparent. The source
	 * decides, not the shade drawn, so a palette or shade range never widens the hot spots.
	 */
	public static int[] hotSpots(int[] recolored, int width, int height, LavaAnimation animation, int frame) {
		int[] out = new int[recolored.length];
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int i = y * width + x;
				int alpha = Math.round((recolored[i] >>> 24) * glow(animation.value(frame, x, y)));
				if (alpha > 0) {
					out[i] = (alpha << 24) | (recolored[i] & 0xFFFFFF);
				}
			}
		}
		return out;
	}

	/** The palette shade of field value {@code v}: {@code shadeAt(palette, shadeIndex(v, range))}. */
	public static int shade(TrimPalette palette, float v, Range range) {
		return shadeAt(palette, shadeIndex(v, range));
	}
}
