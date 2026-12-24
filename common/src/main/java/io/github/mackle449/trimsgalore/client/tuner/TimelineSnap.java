package io.github.mackle449.trimsgalore.client.tuner;

/**
 * Timeline snapping while dragging (pure; workbench {@code snapU} / {@code snapV} / {@code snapOff}): a dragged
 * value lands on the nearest other value within the hit radius (in pixels), unless snapping is off or Alt is held.
 */
public final class TimelineSnap {
	private TimelineSnap() {
	}

	/**
	 * @param value the dragged value, in pixels
	 * @param others the other values' pixel positions (not the dragged one)
	 * @param radius snap when strictly closer than this many pixels
	 * @param free snapping disabled (the Snap button is off, or Alt is held)
	 * @return the nearest of {@code others} within {@code radius}, else {@code value}
	 */
	public static double snap(double value, double[] others, double radius, boolean free) {
		if (free) {
			return value;
		}
		double best = value;
		double bestD = radius;
		for (double o : others) {
			double d = Math.abs(o - value);
			if (d < bestD) {
				bestD = d;
				best = o;
			}
		}
		return best;
	}
}
