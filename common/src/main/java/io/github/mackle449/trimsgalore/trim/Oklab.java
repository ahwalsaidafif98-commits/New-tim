package io.github.mackle449.trimsgalore.trim;

/**
 * sRGB / OKLab conversions (Bjorn Ottosson's matrices): the one copy of this math, used by the client's palette
 * blending and shading ({@code BlendPaletteResolver} delegates here) and by the server's pigment pricing.
 */
public final class Oklab {
	private static final double[] SRGB_TO_LINEAR = new double[256];

	static {
		for (int i = 0; i < 256; i++) {
			SRGB_TO_LINEAR[i] = srgbToLinear(i);
		}
	}

	private Oklab() {
	}

	/** sRGB 0-255 to linear light 0-1 (IEC 61966-2-1). */
	public static double srgbToLinear(int value) {
		double c = value / 255.0;
		return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
	}

	/** {@link #srgbToLinear} through a table (the channel is 0-255). */
	public static double channelToLinear(int channel) {
		return SRGB_TO_LINEAR[channel];
	}

	/** Linear sRGB (0-1 each) to OKLab {L, a, b}. */
	public static double[] linearToOklab(double r, double g, double b) {
		double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
		double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
		double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
		return new double[] {
			0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
			1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
			0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s};
	}

	/** OKLab to linear sRGB {r, g, b}, each clamped to [0, 1] (out-of-gamut colors are clipped). */
	public static double[] oklabToLinear(double lightness, double a, double b) {
		double l = lightness + 0.3963377774 * a + 0.2158037573 * b;
		double m = lightness - 0.1055613458 * a - 0.0638541728 * b;
		double s = lightness - 0.0894841775 * a - 1.2914855480 * b;
		l = l * l * l;
		m = m * m * m;
		s = s * s * s;
		return new double[] {
			clamp01(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s),
			clamp01(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s),
			clamp01(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s)};
	}

	/** Linear light 0-1 to sRGB 0-255, rounded and clamped. */
	public static int linearToSrgb(double linear) {
		double c = linear <= 0.0031308 ? linear * 12.92 : 1.055 * Math.pow(linear, 1 / 2.4) - 0.055;
		return (int) Math.max(0, Math.min(255, Math.round(c * 255.0)));
	}

	/** The OKLab {L, a, b} of an ARGB color (alpha ignored). */
	public static double[] fromArgb(int argb) {
		return linearToOklab(SRGB_TO_LINEAR[(argb >> 16) & 0xFF], SRGB_TO_LINEAR[(argb >> 8) & 0xFF], SRGB_TO_LINEAR[argb & 0xFF]);
	}

	/** An opaque ARGB color from OKLab (gamut-clipped, rounded). */
	public static int toArgb(double lightness, double a, double b) {
		double[] rgb = oklabToLinear(lightness, a, b);
		return 0xFF000000 | linearToSrgb(rgb[0]) << 16 | linearToSrgb(rgb[1]) << 8 | linearToSrgb(rgb[2]);
	}

	private static double clamp01(double v) {
		return Math.max(0.0, Math.min(1.0, v));
	}
}
