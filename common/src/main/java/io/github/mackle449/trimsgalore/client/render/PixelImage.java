package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.trim.TrimPalette;
import net.minecraft.client.resources.palette.Palette;

/**
 * A plain ARGB pixel grid plus exact region comparison, with no GL or NativeImage dependency so it can be
 * unit-tested. Used by the pixel-identity GameTest to compare GPU readbacks and screenshots.
 */
public record PixelImage(int width, int height, int[] argb) {
	public PixelImage {
		if (width < 0 || height < 0 || argb.length != width * height) {
			throw new IllegalArgumentException("Expected " + width + "x" + height + " pixels, got " + argb.length);
		}
	}

	public int get(int x, int y) {
		return argb[y * width + x];
	}

	/** Result of a region comparison; {@code first*} describe the first differing pixel in row-major order. */
	public record Diff(long mismatches, long total, long ignored, int firstX, int firstY, int expected, int actual, int maxChannelDelta) {
		public boolean identical() {
			return mismatches == 0;
		}

		/** One-line description: count, first differing pixel (region-local), expected vs actual. */
		public String describe() {
			if (identical()) {
				return "identical (" + total + " pixels" + ignoredNote() + ")";
			}
			return mismatches + "/" + total + " pixels differ, first at (" + firstX + "," + firstY + ") expected "
				+ hex(expected) + " actual " + hex(actual) + ", max channel delta " + maxChannelDelta + ignoredNote();
		}

		private String ignoredNote() {
			return ignored == 0 ? "" : ", " + ignored + " fully transparent pixels ignored";
		}
	}

	/**
	 * Compares the {@code w x h} region of {@code expected} at ({@code ex},{@code ey}) with the region of
	 * {@code actual} at ({@code ax},{@code ay}), exactly. Regions must lie inside their images
	 * (otherwise {@link IllegalArgumentException}).
	 */
	public static Diff compareRegion(PixelImage expected, int ex, int ey, PixelImage actual, int ax, int ay, int w, int h) {
		return compareRegion(expected, ex, ey, actual, ax, ay, w, h, false);
	}

	/**
	 * As {@link #compareRegion(PixelImage, int, int, PixelImage, int, int, int, int)}; with
	 * {@code ignoreInvisibleRgb}, a pixel whose alpha is 0 on both sides counts as equal whatever its RGB
	 * (invisible when drawn), and is tallied in {@link Diff#ignored()}. Any alpha difference still mismatches.
	 */
	public static Diff compareRegion(PixelImage expected, int ex, int ey, PixelImage actual, int ax, int ay, int w, int h,
		boolean ignoreInvisibleRgb) {
		checkBounds("expected", expected, ex, ey, w, h);
		checkBounds("actual", actual, ax, ay, w, h);
		long mismatches = 0;
		long ignored = 0;
		int firstX = -1;
		int firstY = -1;
		int firstExpected = 0;
		int firstActual = 0;
		int maxDelta = 0;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int e = expected.get(ex + x, ey + y);
				int a = actual.get(ax + x, ay + y);
				if (e != a && ignoreInvisibleRgb && (e >>> 24) == 0 && (a >>> 24) == 0) {
					ignored++;
				} else if (e != a) {
					if (mismatches == 0) {
						firstX = x;
						firstY = y;
						firstExpected = e;
						firstActual = a;
					}
					mismatches++;
					maxDelta = Math.max(maxDelta, maxChannelDelta(e, a));
				}
			}
		}
		return new Diff(mismatches, (long) w * h, ignored, firstX, firstY, firstExpected, firstActual, maxDelta);
	}

	/** Whole-image comparison; differing sizes are reported as every pixel differing. */
	public static Diff compare(PixelImage expected, PixelImage actual) {
		if (expected.width != actual.width || expected.height != actual.height) {
			long total = (long) expected.width * expected.height;
			return new Diff(total, total, 0, 0, 0, 0, 0, 255);
		}
		return compareRegion(expected, 0, 0, actual, 0, 0, expected.width, expected.height);
	}

	/** Converts an RGBA8 readback word ({@code 0xAABBGGRR}, as {@code NativeImage.getPixelABGR}) to ARGB. */
	public static int abgrToArgb(int abgr) {
		return (abgr & 0xFF00FF00) | ((abgr & 0xFF) << 16) | ((abgr >>> 16) & 0xFF);
	}

	/** A {@link TrimPalette} holding a loaded palette's exact colors (vanilla palettes are 8x1 ARGB). */
	public static TrimPalette toTrimPalette(Palette palette) {
		if (palette.size() != TrimPalette.SIZE) {
			throw new IllegalArgumentException("Expected an " + TrimPalette.SIZE + "-color palette, got " + palette.size());
		}
		int[] colors = new int[TrimPalette.SIZE];
		for (int i = 0; i < colors.length; i++) {
			colors[i] = palette.get(i);
		}
		return TrimPalette.of(colors);
	}

	public static String hex(int argb) {
		return String.format("#%08X", argb);
	}

	private static int maxChannelDelta(int a, int b) {
		int max = 0;
		for (int shift = 0; shift < 32; shift += 8) {
			max = Math.max(max, Math.abs(((a >>> shift) & 0xFF) - ((b >>> shift) & 0xFF)));
		}
		return max;
	}

	private static void checkBounds(String name, PixelImage image, int x, int y, int w, int h) {
		if (x < 0 || y < 0 || w < 0 || h < 0 || x + w > image.width || y + h > image.height) {
			throw new IllegalArgumentException(name + " region " + w + "x" + h + " at (" + x + "," + y
				+ ") is outside the " + image.width + "x" + image.height + " image");
		}
	}
}
