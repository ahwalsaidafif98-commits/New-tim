package io.github.mackle449.trimsgalore.client.render.lava;

import io.github.mackle449.trimsgalore.trim.TrimPalette;

/**
 * A looping lava animation as a luminance field {@code v} in [0, 1], pure data (no Minecraft or GL classes). A client
 * loader reads vanilla's animated lava texture at runtime and hands over its frames (never copied into this repo).
 *
 * <p>{@code v} is the source luminance contrast-stretched over the whole animation: the darkest pixel of any frame
 * is 0, the brightest 1. The animation plays the source frames in {@code order} (the {@code .mcmeta} frame list,
 * so lava_still ping-pongs), each for its own duration in ticks, and the last entry flows into the first.
 *
 * <p>Between two consecutive entries the animation cross-fades linearly in {@link #STEPS} sub-steps, which is the
 * set of distinct frames (so there are {@code order.length * STEPS} of them: a bounded texture cache). Sampling is
 * 1:1 per texel with tiling, never stretched: {@code src[(y mod h) * w + (x mod w)]}.
 */
public final class LavaAnimation {
	/** Default cross-fade sub-steps per entry of the frame order. */
	public static final int STEPS = 4;

	/** This animation's cross-fade sub-steps per entry ({@link #STEPS} unless given). */
	private final int steps;

	private final int width;
	private final int height;
	private final float[][] frames;
	private final int[] order;
	/** The source frames' own RGB (row-major, alpha ignored), for the special preset palette; null if not supplied. */
	private final int[][] colors;
	/** {@link #texturePalette}, computed on first use. */
	private TrimPalette texturePalette;
	/** Start tick of each mask frame within the cycle, plus the cycle length at the end. */
	private final double[] starts;

	/**
	 * @param luma      one row-major luminance array per source frame, each {@code width * height}, any scale
	 * @param order     source frame indices in play order (at least 1)
	 * @param durations ticks each entry of {@code order} is shown (each at least 1)
	 */
	public LavaAnimation(int width, int height, float[][] luma, int[] order, int[] durations) {
		this(width, height, luma, null, order, durations);
	}

	/**
	 * As above, also keeping the source frames' ARGB {@code colors} (one array per frame, same shape as {@code luma})
	 * so {@link #texturePalette} can take the texture's own colors.
	 */
	public LavaAnimation(int width, int height, float[][] luma, int[][] colors, int[] order, int[] durations) {
		this(width, height, luma, colors, order, durations, STEPS);
	}

	/** As above with {@code steps} cross-fade sub-steps per entry (at least 1) instead of {@link #STEPS}. */
	public LavaAnimation(int width, int height, float[][] luma, int[][] colors, int[] order, int[] durations, int steps) {
		if (steps < 1) {
			throw new IllegalArgumentException("steps must be at least 1");
		}
		this.steps = steps;
		if (colors != null) {
			if (colors.length != luma.length) {
				throw new IllegalArgumentException("colors must have one array per luma frame");
			}
			for (int[] frame : colors) {
				if (frame.length != width * height) {
					throw new IllegalArgumentException("every color frame must hold width * height pixels");
				}
			}
		}
		this.colors = colors;
		if (width <= 0 || height <= 0 || luma.length == 0) {
			throw new IllegalArgumentException("need a non-empty source animation");
		}
		if (order.length == 0 || order.length != durations.length) {
			throw new IllegalArgumentException("order and durations must be the same non-zero length");
		}
		float min = Float.POSITIVE_INFINITY;
		float max = Float.NEGATIVE_INFINITY;
		for (float[] frame : luma) {
			if (frame.length != width * height) {
				throw new IllegalArgumentException("every frame must hold width * height pixels");
			}
			for (float l : frame) {
				min = Math.min(min, l);
				max = Math.max(max, l);
			}
		}
		for (int i = 0; i < order.length; i++) {
			if (order[i] < 0 || order[i] >= luma.length) {
				throw new IllegalArgumentException("frame order entry " + order[i] + " is out of range");
			}
			if (durations[i] < 1) {
				throw new IllegalArgumentException("frame durations must be at least 1 tick");
			}
		}
		this.width = width;
		this.height = height;
		this.order = order.clone();
		float span = max - min;
		this.frames = new float[luma.length][];
		for (int f = 0; f < luma.length; f++) {
			frames[f] = new float[luma[f].length];
			for (int i = 0; i < luma[f].length; i++) {
				frames[f][i] = span <= 0 ? 0f : (luma[f][i] - min) / span;
			}
		}
		int count = order.length * steps;
		this.starts = new double[count + 1];
		for (int e = 0; e < order.length; e++) {
			for (int k = 0; k < steps; k++) {
				starts[e * steps + k + 1] = starts[e * steps + k] + durations[e] / (double) steps;
			}
		}
	}

	/** True if the real source colors are available ({@link #texturePalette}). */
	public boolean hasColors() {
		return colors != null;
	}

	public int width() {
		return width;
	}

	public int height() {
		return height;
	}

	/** Distinct mask frames in one loop. */
	public int frameCount() {
		return order.length * steps;
	}

	/** Length of one loop in ticks at speed 1. */
	public double cycleTicks() {
		return starts[starts.length - 1];
	}

	/** The source frame index shown at the start of mask frame {@code frame} (frames wrap). */
	public int sourceFrame(int frame) {
		return order[Math.floorMod(frame, frameCount()) / steps];
	}

	/**
	 * The mask frame at a client time in ticks, at {@code speed} times normal pace: always in [0, frameCount),
	 * periodic in {@code cycleTicks() / speed} and deterministic.
	 */
	public int frameAt(double timeTicks, double speed) {
		return frameAt(timeTicks, speed, true);
	}

	/**
	 * As {@link #frameAt(double, double)}; without {@code smoothing} the frame snaps to the start of its source entry,
	 * so each source frame shows as it is (no cross-fade).
	 */
	public int frameAt(double timeTicks, double speed, boolean smoothing) {
		int frame = frameAtScaled(timeTicks * speed);
		return smoothing ? frame : frame - frame % steps;
	}

	private int frameAtScaled(double t) {
		if (!Double.isFinite(t)) {
			return 0;
		}
		double cycle = cycleTicks();
		double pos = t - Math.floor(t / cycle) * cycle;
		int lo = 0;
		int hi = frameCount() - 1;
		while (lo < hi) {
			int mid = (lo + hi + 1) >>> 1;
			if (starts[mid] <= pos) {
				lo = mid;
			} else {
				hi = mid - 1;
			}
		}
		return lo;
	}

	/**
	 * {@code v} in [0, 1] at texel (x, y) of mask frame {@code frame}: the cross-fade of this entry source frame
	 * toward the next entry source frame, sampled 1:1 with tiling.
	 */
	public float value(int frame, int x, int y) {
		int f = Math.floorMod(frame, frameCount());
		int entry = f / steps;
		float t = (f % steps) / (float) steps;
		int i = Math.floorMod(y, height) * width + Math.floorMod(x, width);
		float a = frames[order[entry]][i];
		float b = frames[order[(entry + 1) % order.length]][i];
		return a + (b - a) * t;
	}

	/**
	 * The special preset palette of this texture (workbench {@code texPal}): every texel of every entry of the play
	 * order, binned by its field value {@code v} (the same value the shading uses), shade = OKLab mean of its bin
	 * ({@link io.github.mackle449.trimsgalore.client.render.SpecialPresets#texturePalette}). Memoized (one animation
	 * per source per reload). Requires {@link #hasColors}.
	 */
	public synchronized TrimPalette texturePalette() {
		if (colors == null) {
			throw new IllegalStateException("this animation has no colors");
		}
		if (texturePalette == null) {
			int[][] entryColors = new int[order.length][];
			float[][] entryValues = new float[order.length][];
			for (int e = 0; e < order.length; e++) {
				entryColors[e] = colors[order[e]];
				entryValues[e] = frames[order[e]];
			}
			texturePalette = io.github.mackle449.trimsgalore.client.render.SpecialPresets.texturePalette(entryColors, entryValues);
		}
		return texturePalette;
	}
}
