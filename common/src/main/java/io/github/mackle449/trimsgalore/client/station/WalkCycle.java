package io.github.mackle449.trimsgalore.client.station;

/**
 * The station 3D view's walk cycle (user, 2026-12-02): a vanilla-like looping walk, each limb swinging sinusoidally
 * about its standing pose's x rotation. The right leg swings {@link #LEG} degrees, the left leg opposite; each arm
 * swings {@link #ARM} degrees opposite its own side's leg. No game state.
 */
public final class WalkCycle {
	/** Leg swing amplitude, degrees. */
	public static final float LEG = 30.0f;
	/** Arm swing amplitude, degrees. */
	public static final float ARM = 20.0f;
	/** Steps per second (one full left-right cycle). */
	public static final float CYCLES_PER_SECOND = 1.0f;
	/** Game ticks after which the phase repeats exactly (keeps the float time small). */
	private static final long WRAP_TICKS = 2000;

	private WalkCycle() {
	}

	/** Smooth time in seconds from the game time and the frame's partial tick, wrapped where the cycle repeats. */
	public static float seconds(long gameTime, float partialTick) {
		return (Math.floorMod(gameTime, WRAP_TICKS) + partialTick) / 20.0f;
	}

	/** The right leg's x offset (degrees) at {@code seconds}; the left leg takes the negative. */
	public static float leg(float seconds) {
		return LEG * wave(seconds);
	}

	/** The right arm's x offset (degrees) at {@code seconds}, opposite the right leg; the left arm takes the negative. */
	public static float arm(float seconds) {
		return -ARM * wave(seconds);
	}

	private static float wave(float seconds) {
		return (float) Math.sin(2.0 * Math.PI * CYCLES_PER_SECOND * seconds);
	}
}
