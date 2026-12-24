package io.github.mackle449.trimsgalore.client.render.overlay;

import io.github.mackle449.trimsgalore.trim.TrimPalette;

/**
 * The twinkling style's overlay, computed from numbers and never repeating. The workbench runs the same algorithm in
 * JS, so keep the integer math bit-identical (Java int overflow == JS {@code Math.imul} / {@code >>> 0}).
 *
 * <p>Time is quantized to half ticks ({@link #frameAt}: the step is {@code floor(t * 2)}, the cache key). Each pixel of
 * a {@link #TILE} tile (wrapping at its edges; the tile repeats across the trim texture) has its own sparkle: a cycle of
 * {@code C = 256 / sparklesPerTick} ticks, staggered per pixel by a hash; in every cycle the sparkle starts at a new
 * hashed moment, so it never repeats. It eases as {@code peak * sin^2(pi u / D)} (u = ticks since it started, D =
 * {@code sparkleTicks}): exactly 0 at its start and its end (a {@code blink} holds {@code peak} for the whole length). If D >= C the pixel is always lit at {@code peak}. The
 * final alpha is the {@link TwinklingParams.Kernel} (standard: a 3x3 halo, centre 1, orthogonal 0.35, diagonal 0.15,
 * wrapping) times {@link #HALO_SCALE}, capped at 1.
 *
 * <p>Pure and deterministic: the same inputs give the same output. Equality is by value, so the overlay texture cache
 * keys it directly.
 *
 * <p>{@code shades} (null for the standard style: one tint for every sparkle) makes each sparkle one random shade of that
 * palette ({@link #shade}: hashed from its centre pixel and cycle, as the workbench's {@code twColor} "random"); the frame
 * then carries its own colors ({@link #colored}) and is drawn untinted. Special Twinkling uses this (the opal preset).
 */
public record TwinklingMask(TwinklingParams params, TrimPalette shades, boolean under) implements OverlayMask {
	public static final int TILE = 64;
	public static final int STEPS_PER_TICK = 2;
	public static final double HALO_ORTHOGONAL = 0.35;
	public static final double HALO_DIAGONAL = 0.15;
	public static final double HALO_SCALE = 1.0; // (user, 2026-11-12: was 0.54)

	/** A mask whose sparkles all share one tint (the standard style), or {@code shades} one random shade each. */
	public TwinklingMask(TwinklingParams params, TrimPalette shades) {
		this(params, shades, false);
	}

	/** A mask whose sparkles all share one tint (the standard style). */
	public TwinklingMask(TwinklingParams params) {
		this(params, null);
	}

	/**
	 * A mask whose sparkles take the shade under them ({@code shades[i]} for a texel of shade {@code i}); the frame is built
	 * with the trim texture's own shade indices ({@link #fillColors(long, int, int, int[], int[])}).
	 */
	public static TwinklingMask under(TwinklingParams params, TrimPalette shades) {
		return new TwinklingMask(params, shades, true);
	}

	/** The standard Twinkling style's mask. */
	public TwinklingMask() {
		this(TwinklingParams.DEFAULT);
	}

	/** A mask with the default peak. */
	public static TwinklingMask of(double sparklesPerTick, int sparkleTicks) {
		return new TwinklingMask(TwinklingParams.of(sparklesPerTick, sparkleTicks));
	}

	/** Ticks per cycle of one pixel. */
	public double cycleTicks() {
		return 256.0 / params.sparklesPerTick();
	}

	@Override
	public long frameAt(double timeTicks) {
		return Double.isFinite(timeTicks) ? (long) Math.floor(timeTicks * STEPS_PER_TICK) : 0;
	}

	/** A hash of (x, y, n, salt) in [0, 1): 32-bit integer math, mirrored in the workbench. */
	public static double hash(int x, int y, int n, int salt) {
		int h = x * 0x27D4EB2D;
		h ^= y * 0x165667B1;
		h ^= n * 0x9E3779B1;
		h ^= salt * 0x85EBCA77;
		h ^= h >>> 16;
		h *= 0x85EBCA6B;
		h ^= h >>> 13;
		h *= 0xC2B2AE35;
		h ^= h >>> 16;
		return (h & 0xFFFFFFFFL) / 4294967296.0;
	}

	/** The absolute tick at which pixel (x, y)'s sparkle of its own cycle {@code n} starts. */
	public double sparkleStart(int x, int y, int n) {
		double c = cycleTicks();
		return n * c + hash(x, y, n, 2) * (c - params.sparkleTicks()) - hash(x, y, 0, 1) * c;
	}

	/** Which of the 8 shades the sparkle of centre pixel (x, y) in its cycle {@code n} takes: {@code floor(hash * 8)}. */
	public static int shade(int x, int y, int n) {
		return (int) (hash(x, y, n, 4) * TrimPalette.SIZE);
	}

	/** The cycle number pixel (x, y)'s sparkle is in at {@code t} ticks. */
	private int cycleAt(int x, int y, double t) {
		double c = cycleTicks();
		return (int) (long) Math.floor((t + hash(x, y, 0, 1) * c) / c);
	}

	/** One tile pixel's own sparkle intensity in [0, peak] at {@code t} ticks (x, y already in [0, TILE)). */
	public double source(int x, int y, double t) {
		double c = cycleTicks();
		double d = params.sparkleTicks();
		if (d >= c) {
			return params.peak();
		}
		double s = t + hash(x, y, 0, 1) * c;
		int n = (int) (long) Math.floor(s / c);
		double u = s - n * c;
		double start = hash(x, y, n, 2) * (c - d);
		if (u < start || u >= start + d) {
			return 0;
		}
		if (params.blink()) {
			return params.peak();
		}
		double sin = Math.sin(Math.PI * (u - start) / d);
		return params.peak() * sin * sin;
	}

	/** The final overlay alpha in [0, 1] of tile pixel (x, y) at {@code t} ticks: the halo of the neighbours' sparkles. */
	public double alpha(int x, int y, double t) {
		double best = 0;
		TwinklingParams.Kernel kernel = params.kernel();
		for (int k = 0; k < kernel.size(); k++) {
			best = Math.max(best, kernel.weight(k) * source(Math.floorMod(x + kernel.dx(k), TILE), Math.floorMod(y + kernel.dy(k), TILE), t));
		}
		return Math.min(1.0, HALO_SCALE * best);
	}

	@Override
	public boolean colored() {
		return shades != null;
	}

	@Override
	public boolean fullBright() {
		return params.glow();
	}

	@Override
	public boolean needsShadeIndices() {
		return under;
	}

	/**
	 * One step's tile of sparkle colors (RGB, row-major, TILE x TILE; empty unless {@link #colored}): a pixel takes the shade
	 * of the sparkle that gives it its alpha (the strongest weighted neighbour, the first on ties).
	 */
	public int[] colorTile(long step) {
		int[] out = new int[TILE * TILE];
		if (shades == null || under) {
			return out;
		}
		double t = step / (double) STEPS_PER_TICK;
		double[] sources = new double[TILE * TILE];
		for (int y = 0; y < TILE; y++) {
			for (int x = 0; x < TILE; x++) {
				sources[y * TILE + x] = source(x, y, t);
			}
		}
		for (int y = 0; y < TILE; y++) {
			for (int x = 0; x < TILE; x++) {
				double best = -1;
				int bx = x;
				int by = y;
				TwinklingParams.Kernel kernel = params.kernel();
				for (int k = 0; k < kernel.size(); k++) {
					int nx = Math.floorMod(x + kernel.dx(k), TILE);
					int ny = Math.floorMod(y + kernel.dy(k), TILE);
					double v = kernel.weight(k) * sources[ny * TILE + nx];
					if (v > best) {
						best = v;
						bx = nx;
						by = ny;
					}
				}
				out[y * TILE + x] = shades.color(shade(bx, by, cycleAt(bx, by, t))) & 0xFFFFFF;
			}
		}
		return out;
	}

	@Override
	public void fillColors(long frame, int width, int height, int[] shadeIndex, int[] outRgb) {
		if (!under) {
			fillColors(frame, width, height, outRgb);
			return;
		}
		for (int i = 0; i < width * height; i++) {
			outRgb[i] = shades.color(Math.clamp(shadeIndex[i], 0, TrimPalette.SIZE - 1)) & 0xFFFFFF;
		}
	}

	@Override
	public void fillColors(long frame, int width, int height, int[] outRgb) {
		int[] tile = colorTile(frame);
		for (int y = 0; y < height; y++) {
			int row = (y % TILE) * TILE;
			for (int x = 0; x < width; x++) {
				outRgb[y * width + x] = tile.length == 0 ? 0xFFFFFF : tile[row + x % TILE];
			}
		}
	}

	/** One step's tile as intensities 0..255 (row-major, TILE x TILE). */
	public int[] tile(long step) {
		double t = step / (double) STEPS_PER_TICK;
		double[] sources = new double[TILE * TILE];
		for (int y = 0; y < TILE; y++) {
			for (int x = 0; x < TILE; x++) {
				sources[y * TILE + x] = source(x, y, t);
			}
		}
		int[] out = new int[TILE * TILE];
		for (int y = 0; y < TILE; y++) {
			for (int x = 0; x < TILE; x++) {
				double best = 0;
				TwinklingParams.Kernel kernel = params.kernel();
				for (int k = 0; k < kernel.size(); k++) {
					best = Math.max(best, kernel.weight(k) * sources[Math.floorMod(y + kernel.dy(k), TILE) * TILE + Math.floorMod(x + kernel.dx(k), TILE)]);
				}
				out[y * TILE + x] = (int) Math.clamp(Math.round(Math.min(1.0, HALO_SCALE * best) * 255), 0, 255);
			}
		}
		return out;
	}

	@Override
	public void fill(long frame, int width, int height, int[] trimAlpha, int[] outAlpha) {
		int n = width * height;
		if (trimAlpha.length < n || outAlpha.length < n) {
			throw new IllegalArgumentException("arrays must hold width * height = " + n + " pixels");
		}
		int[] tile = tile(frame);
		for (int y = 0; y < height; y++) {
			int row = (y % TILE) * TILE;
			for (int x = 0; x < width; x++) {
				int p = y * width + x;
				outAlpha[p] = trimAlpha[p] == 0 ? 0 : tile[row + x % TILE];
			}
		}
	}
}
