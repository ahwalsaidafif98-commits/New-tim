package io.github.mackle449.trimsgalore.client.render.overlay;

/**
 * The numbers behind the twinkling overlay (a record so the dust tuner can add more later). The defaults are the
 * standard Twinkling style.
 *
 * @param sparklesPerTick new sparkle centres per tick per 16x16 texels; each texel has a cycle of
 *                        {@code 256 / sparklesPerTick} ticks with one sparkle in it
 * @param sparkleTicks    how long one sparkle lasts, in ticks
 * @param peak            the intensity every sparkle reaches, in (0, 1]
 */
public record TwinklingParams(double sparklesPerTick, int sparkleTicks, double peak, boolean blink, Kernel kernel, boolean glow) {
	/**
	 * A sparkle's footprint: offsets (dx, dy) with weights, scanned dy-outer, dx-inner (the strongest weighted neighbour wins,
	 * the first on ties). {@code HALO} is the standard 3x3 (centre 1, orthogonal 0.35, diagonal 0.15); the others are the
	 * workbench's {@code TW_KER}.
	 */
	public enum Kernel {
		PIXEL(0),
		HALO(1),
		CROSS(2),
		BLOOM(2);

		private final int[] dx;
		private final int[] dy;
		private final double[] weight;

		Kernel(int reach) {
			java.util.List<double[]> list = new java.util.ArrayList<>();
			for (int y = -reach; y <= reach; y++) {
				for (int x = -reach; x <= reach; x++) {
					double w = switch (name()) {
						case "PIXEL" -> 1;
						case "HALO" -> x == 0 && y == 0 ? 1.0 : (x == 0 || y == 0 ? 0.35 : 0.15);
						case "CROSS" -> x == 0 && y == 0 ? 1.0 : (x == 0 || y == 0 ? (Math.abs(x + y) == 1 ? 0.6 : 0.25) : 0);
						default -> Math.hypot(x, y) <= 2.3 ? Math.exp(-(x * x + y * y) / 1.6) : 0;
					};
					if (w > 0) {
						list.add(new double[] {x, y, w});
					}
				}
			}
			dx = new int[list.size()];
			dy = new int[list.size()];
			weight = new double[list.size()];
			for (int i = 0; i < dx.length; i++) {
				dx[i] = (int) list.get(i)[0];
				dy[i] = (int) list.get(i)[1];
				weight[i] = list.get(i)[2];
			}
		}

		public int size() {
			return dx.length;
		}

		public int dx(int i) {
			return dx[i];
		}

		public int dy(int i) {
			return dy[i];
		}

		public double weight(int i) {
			return weight[i];
		}
	}

	public static final double DEFAULT_SPARKLES_PER_TICK = (double) (32f / 3f); // the old loop's rate, as the style's float (JS: Math.fround(32 / 3))
	public static final int DEFAULT_SPARKLE_TICKS = 8;
	public static final double DEFAULT_PEAK = 1.0;
	public static final TwinklingParams DEFAULT = new TwinklingParams(DEFAULT_SPARKLES_PER_TICK, DEFAULT_SPARKLE_TICKS, DEFAULT_PEAK);

	/** The given rate, length and peak with the standard look: smooth, halo, full-bright. */
	public TwinklingParams(double sparklesPerTick, int sparkleTicks, double peak) {
		this(sparklesPerTick, sparkleTicks, peak, false, Kernel.HALO, true);
	}

	public TwinklingParams {
		if (!(sparklesPerTick > 0) || !Double.isFinite(sparklesPerTick) || sparkleTicks < 1 || !(peak > 0 && peak <= 1)) {
			throw new IllegalArgumentException("need sparklesPerTick > 0, sparkleTicks >= 1 and peak in (0, 1], got "
				+ sparklesPerTick + ", " + sparkleTicks + ", " + peak);
		}
	}

	/** The given rate and length with the default peak. */
	public static TwinklingParams of(double sparklesPerTick, int sparkleTicks) {
		return new TwinklingParams(sparklesPerTick, sparkleTicks, DEFAULT_PEAK);
	}
}
