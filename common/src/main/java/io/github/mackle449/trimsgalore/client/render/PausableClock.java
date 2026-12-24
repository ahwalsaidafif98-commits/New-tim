package io.github.mackle449.trimsgalore.client.render;

/**
 * The style clock across pauses (pure). A singleplayer pause screen (the advancements screen, the game menu) freezes the
 * level's game time, which froze every trim animation in those screens. This clock is game time plus an offset that grows
 * by real time (20 ticks per second) only while paused: continuous and never going back, and equal to plain game time
 * until the first pause (servers never pause, so multiplayer clients stay in step with each other).
 */
public final class PausableClock {
	private static final double NANOS_PER_TICK = 50_000_000.0;

	private double offset;
	private long pausedSince = Long.MIN_VALUE;

	/** The time in ticks for the level's {@code gameTime} (with partial tick), whether the game is paused, at {@code nanos}. */
	public double time(double gameTime, boolean paused, long nanos) {
		if (paused) {
			if (pausedSince != Long.MIN_VALUE) {
				offset += (nanos - pausedSince) / NANOS_PER_TICK;
			}
			pausedSince = nanos;
		} else {
			pausedSince = Long.MIN_VALUE;
		}
		return gameTime + offset;
	}

	/**
	 * Ticks this clock is ahead of game time (as of the last {@link #time} call): 0 until the first pause. Voided's shader
	 * reads game time itself, so it adds this ({@code VoidedColors#timeTexel}).
	 */
	public double offset() {
		return offset;
	}

	/** Back to plain game time (a new world). */
	public void reset() {
		offset = 0;
		pausedSince = Long.MIN_VALUE;
	}
}
