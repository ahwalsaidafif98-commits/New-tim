package io.github.mackle449.trimsgalore.client.mortar;

/**
 * Client-only spin of one mortar (pestle + items share the angle). Every grind step moves a target angle on by a full
 * turn plus 137.5 degrees, and a critically damped spring (angular speed capped) chases it, so spamming spins faster
 * and the pestle never rests where it started. Pure; time is passed in.
 */
public final class MortarSpin {
	public static final double STIFFNESS = 40.0;
	public static final double DAMPING = 2.0 * Math.sqrt(STIFFNESS);
	public static final double MAX_SPEED = 50.0;
	public static final double STEP = Math.TAU + Math.toRadians(137.5);
	private static final double MAX_SUBSTEP = 1.0 / 120.0;
	private static final double MAX_FRAME = 0.25;

	private double angle;
	private double target;
	private double speed;
	private int lastProgress;
	private int lastSteps;
	private int lastCount;
	private double lastTime = Double.NaN;
	private boolean seen;

	/** Notes the bowl's state (a progress increase of exactly one step, or the last step emptying the bowl, adds a turn; any bigger jump, e.g. after leaving render range, snaps silently). */
	public void observe(int progress, int steps, int count) {
		boolean finished = count == 0 && lastCount > 0 && progress == 0 && lastProgress == lastSteps - 1;
		if (seen && (progress == lastProgress + 1 || finished)) {
			target += STEP;
		}
		seen = true;
		lastProgress = progress;
		lastSteps = steps;
		lastCount = count;
	}

	/** Advances to {@code time} (seconds, any origin) and returns the angle in radians. */
	public double angleAt(double time) {
		double dt = Double.isNaN(lastTime) ? 0.0 : Math.max(0.0, Math.min(time - lastTime, MAX_FRAME));
		lastTime = time;
		while (dt > 0.0) {
			double h = Math.min(dt, MAX_SUBSTEP);
			speed += (STIFFNESS * (target - angle) - DAMPING * speed) * h;
			speed = Math.max(-MAX_SPEED, Math.min(MAX_SPEED, speed));
			angle += speed * h;
			dt -= h;
		}
		return angle;
	}

	public double target() {
		return target;
	}
}
