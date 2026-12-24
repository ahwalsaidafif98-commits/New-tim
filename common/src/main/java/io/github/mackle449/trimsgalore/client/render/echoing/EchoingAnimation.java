package io.github.mackle449.trimsgalore.client.render.echoing;

import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * The Echoing base look as pure data: an animated texture ({@code block/sculk}, read at runtime by the client loader,
 * never copied) as a fractional <b>palette index</b> per texel. The texture's distinct colors are ranked by Rec.709
 * luminance, lightest first, and rank {@code i} of {@code n} becomes index {@code i * 7 / (n - 1)} (vanilla sculk has
 * exactly 8 colors, so rank = shade). Frames cross-fade by interpolating that index (the workbench {@code sculkIdx}),
 * quantized to {@link #STEPS} sub-steps per source frame so the texture cache sees a bounded set of frames.
 *
 * <p>Sampling is 1:1 with tiling, like {@link LavaAnimation}. Special trims draw with {@link #palette()}: the
 * texture's own colors in rank order, so integer indices give its exact pixels.
 */
public final class EchoingAnimation {
	/** Playback speed relative to the texture's mcmeta durations (user, 2026-11-12: twice vanilla). Applied to time. */
	public static final double SPEED = 2.0;

	/** Cross-fade sub-steps per source frame (sculk: 20 ticks per frame at {@link #SPEED} 2 = 10 ticks, so a step every tick). */
	public static final int STEPS = 10;

	private final LavaAnimation ranks;
	private final int[] rankedColors;
	private final TrimPalette palette;

	private EchoingAnimation(LavaAnimation ranks, int[] rankedColors) {
		this.ranks = ranks;
		this.rankedColors = rankedColors;
		int[] own = new int[TrimPalette.SIZE];
		int n = rankedColors.length;
		for (int i = 0; i < own.length; i++) {
			// Exactly 8 colors map one for one; any other count is resampled by rank (n = 1: one flat color).
			own[i] = 0xFF000000 | rankedColors[n == TrimPalette.SIZE ? i : (int) Math.round(i * (n - 1) / (TrimPalette.SIZE - 1.0))];
		}
		this.palette = TrimPalette.of(own);
	}

	/**
	 * @param colors    one row-major ARGB array per source frame (alpha ignored), each {@code width * height}
	 * @param order     source frame indices in play order
	 * @param durations ticks each entry of {@code order} is shown
	 */
	public static EchoingAnimation of(int width, int height, int[][] colors, int[] order, int[] durations) {
		int[] ranked = rankedColors(colors);
		Map<Integer, Float> rank = new HashMap<>();
		for (int i = 0; i < ranked.length; i++) {
			rank.put(ranked[i], ranked.length <= 1 ? 0f : i * (TrimPalette.SIZE - 1f) / (ranked.length - 1));
		}
		float[][] index = new float[colors.length][];
		for (int f = 0; f < colors.length; f++) {
			index[f] = new float[colors[f].length];
			for (int i = 0; i < colors[f].length; i++) {
				index[f][i] = rank.get(colors[f][i] & 0xFFFFFF);
			}
		}
		// LavaAnimation stretches its field over min..max: ranks span 0..7, so value * 7 is the index again.
		return new EchoingAnimation(new LavaAnimation(width, height, index, null, order, durations, STEPS), ranked);
	}

	/** The distinct RGB colors of all frames (alpha ignored), lightest (Rec.709) first; ties by RGB value. */
	public static int[] rankedColors(int[][] colors) {
		Set<Integer> distinct = new LinkedHashSet<>();
		for (int[] frame : colors) {
			for (int argb : frame) {
				distinct.add(argb & 0xFFFFFF);
			}
		}
		return distinct.stream()
			.sorted(Comparator.comparingDouble((Integer rgb) -> -luminance(rgb)).thenComparingInt(rgb -> rgb))
			.mapToInt(Integer::intValue).toArray();
	}

	/** Rec.709 luminance of an RGB color on its sRGB values (0..255). */
	public static double luminance(int rgb) {
		return 0.2126 * ((rgb >> 16) & 0xFF) + 0.7152 * ((rgb >> 8) & 0xFF) + 0.0722 * (rgb & 0xFF);
	}

	/** Distinct colors in the texture (8 for vanilla sculk). */
	public int colorCount() {
		return rankedColors.length;
	}

	/** The distinct colors, lightest first (RGB, no alpha). */
	public int[] rankedColors() {
		return Arrays.copyOf(rankedColors, rankedColors.length);
	}

	/** The texture's own colors as a palette (rank order): what special trims draw with. */
	public TrimPalette palette() {
		return palette;
	}

	public int width() {
		return ranks.width();
	}

	public int height() {
		return ranks.height();
	}

	/** Distinct frames in one loop. */
	public int frameCount() {
		return ranks.frameCount();
	}

	/** The frame at a client time in ticks (periodic, deterministic). */
	public int frameAt(double timeTicks) {
		return frameAt(timeTicks, SPEED);
	}

	/** The frame at a client time at a style's breathing speed (a multiplier on the texture's own frame rate). */
	public int frameAt(double timeTicks, double speed) {
		return ranks.frameAt(timeTicks, speed);
	}

	/** The fractional palette index (0 = lightest, 7 = darkest) at texel (x, y) of {@code frame}, tiled. */
	public double index(int frame, int x, int y) {
		return ranks.value(frame, x, y) * (TrimPalette.SIZE - 1.0);
	}
}
