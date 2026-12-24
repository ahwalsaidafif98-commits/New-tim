package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure pixel mapping for the trimming dust icon (no GL, no NativeImage): reskins the vanilla redstone texture
 * with a blended palette. The source texture is read from the client's resources at runtime and never shipped.
 *
 * <p>Rule: every pixel with alpha &gt; 0 is a shade (distinct RGB). Shades are ranked by luminance, brightest first.
 * With at most {@link TrimPalette#SIZE} shades, rank r of n maps to palette index {@code round(r * 7 / (n - 1))}
 * (n = 1 maps to 0), so the ranks spread over 0-7. With more shades, luminance is quantized into 8 equal bins
 * between the brightest and darkest shade (bin 0 = brightest). Alpha-0 pixels are unchanged; other pixels take the
 * palette color with alpha scaled by the source alpha.
 */
public final class DustIconMapper {
	private DustIconMapper() {
	}

	/** Rec. 709 luminance of an ARGB color, 0-255 scale (alpha ignored). */
	public static double luminance(int argb) {
		return 0.2126 * ((argb >> 16) & 0xFF) + 0.7152 * ((argb >> 8) & 0xFF) + 0.0722 * (argb & 0xFF);
	}

	/** Maps each visible shade of {@code argb} (RGB, alpha ignored) to a palette index 0-7. */
	public static Map<Integer, Integer> shadeIndices(int[] argb) {
		Map<Integer, Integer> shades = new HashMap<>();
		List<Integer> distinct = new ArrayList<>();
		for (int pixel : argb) {
			if ((pixel >>> 24) != 0 && shades.putIfAbsent(pixel & 0xFFFFFF, 0) == null) {
				distinct.add(pixel & 0xFFFFFF);
			}
		}
		// Brightest first; equal luminance ordered by RGB so the result is deterministic.
		distinct.sort(Comparator.<Integer>comparingDouble(DustIconMapper::luminance).reversed().thenComparing(Comparator.naturalOrder()));
		int n = distinct.size();
		int last = TrimPalette.SIZE - 1;
		if (n <= TrimPalette.SIZE) {
			for (int r = 0; r < n; r++) {
				shades.put(distinct.get(r), n == 1 ? 0 : Math.round((float) r * last / (n - 1)));
			}
		} else {
			double max = luminance(distinct.get(0));
			double range = max - luminance(distinct.get(n - 1));
			for (int color : distinct) {
				int bin = range == 0 ? 0 : (int) ((max - luminance(color)) / range * TrimPalette.SIZE);
				shades.put(color, Math.min(last, bin));
			}
		}
		return shades;
	}

	/** Recolors {@code argb} (the redstone texture) with {@code palette}; returns a new array. */
	public static int[] remap(int[] argb, TrimPalette palette) {
		return remap(argb, shadeIndices(argb), palette);
	}

	/** As {@link #remap(int[], TrimPalette)} with the pixels' {@link #shadeIndices} already known. */
	static int[] remap(int[] argb, Map<Integer, Integer> indices, TrimPalette palette) {
		int[] out = new int[argb.length];
		for (int i = 0; i < out.length; i++) {
			int pixel = argb[i];
			int alpha = pixel >>> 24;
			if (alpha == 0) {
				out[i] = pixel;
				continue;
			}
			int color = palette.color(indices.get(pixel & 0xFFFFFF));
			int outAlpha = Math.round(alpha * (color >>> 24) / 255f);
			out[i] = outAlpha << 24 | (color & 0xFFFFFF);
		}
		return out;
	}
}
