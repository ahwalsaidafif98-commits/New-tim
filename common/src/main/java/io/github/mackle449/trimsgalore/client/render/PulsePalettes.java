package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Pulsing's palette at a moment, computed once per distinct step: the OKLab math ({@link StyleRenderer#shiftPalette},
 * {@link RainbowPulse#timeline}) runs only for a (palette, step) not seen yet, however many pieces and frames ask for
 * it. Bounded, dropped on resource reload (the timeline's ramps come from resource palettes). Pure apart from that.
 */
final class PulsePalettes {
	/** Room for several loops' worth of steps (special Pulsing has 640 per loop). */
	static final int MAX_ENTRIES = 4096;

	/** A plain slide's step: the shift in quarter shades, which is all {@code shiftPalette} reads of it. */
	private record Slide(TrimPalette palette, boolean loop, int quarters) {
	}

	/**
	 * A timeline step: the exact loop fraction. Effects and ramps compare by identity (effective effects are memoized,
	 * so one trim keeps one instance; hashing a timeline's stops on every draw would cost more than it saves).
	 */
	private static final class Timeline {
		private final TrimPalette palette;
		private final StyleEffect.Pulsing effect;
		private final RainbowPulse ramps;
		private final long loopFraction;

		private Timeline(TrimPalette palette, StyleEffect.Pulsing effect, RainbowPulse ramps, long loopFraction) {
			this.palette = palette;
			this.effect = effect;
			this.ramps = ramps;
			this.loopFraction = loopFraction;
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Timeline t && loopFraction == t.loopFraction && effect == t.effect && ramps == t.ramps
				&& palette.equals(t.palette);
		}

		@Override
		public int hashCode() {
			return 31 * (31 * palette.hashCode() + System.identityHashCode(effect)) + Long.hashCode(loopFraction);
		}
	}

	private static final Map<Object, TrimPalette> MEMO = new LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Object, TrimPalette> eldest) {
			return size() > MAX_ENTRIES;
		}
	};
	private static long computed;

	private PulsePalettes() {
	}

	/**
	 * {@code palette} as {@code effect} shows it at {@code time} (client ticks): the timeline (own curve or color
	 * stops) in half-tick steps with {@code ramps}, else the plain slide.
	 */
	static synchronized TrimPalette at(StyleEffect.Pulsing effect, TrimPalette palette, double time, Supplier<RainbowPulse> ramps) {
		if (effect.usesTimeline()) { // own curve or color stops: the tuner's timeline, half-tick steps
			double t = Math.round(time / StyleRenderer.RAINBOW_PULSE_STEP) * StyleRenderer.RAINBOW_PULSE_STEP;
			double u = ((t / effect.periodTicks()) % 1 + 1) % 1; // all RainbowPulse.timeline reads of the time
			RainbowPulse pulse = ramps.get();
			Timeline key = new Timeline(palette, effect, pulse, Double.doubleToLongBits(u));
			TrimPalette known = MEMO.get(key);
			if (known == null) {
				known = pulse.timeline(palette, t, effect);
				computed++;
				MEMO.put(key, known);
			}
			return known;
		}
		long whole = (long) Math.floor(time);
		float shift = StyleRenderer.shift(effect, whole, (float) (time - whole));
		float max = effect.loop() ? TrimPalette.SIZE : TrimPalette.SIZE - 1f;
		Slide key = new Slide(palette, effect.loop(), Math.round(Math.clamp(shift, 0f, max) * StyleRenderer.SHIFT_STEPS_PER_INDEX));
		TrimPalette known = MEMO.get(key);
		if (known == null) {
			known = StyleRenderer.shiftPalette(palette, shift, effect.loop());
			computed++;
			MEMO.put(key, known);
		}
		return known;
	}

	/** Palettes computed (not served from the memo) since startup. */
	static synchronized long computed() {
		return computed;
	}

	static synchronized int size() {
		return MEMO.size();
	}

	static synchronized void clear() {
		MEMO.clear();
	}
}
