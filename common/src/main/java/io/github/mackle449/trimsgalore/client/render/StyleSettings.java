package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.ResolvedTrim;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.util.StringRepresentable;

/**
 * The one effective-settings step (Dust Tuner step 2a): the numbers a trim's style draws with, in this order:
 * <ol>
 *   <li>the style's effect JSON ({@link StyleEffect}),</li>
 *   <li>the special preset ({@link SpecialPresets#presetSettings}) if the trim is special,</li>
 *   <li>each param the trim explicitly sets ({@code style_params}); an absent param keeps the value from above.</li>
 * </ol>
 * A trim with no params is exactly the effect (and preset), so standard looks never change. Pure; params are expected
 * to be sanitized already ({@code TrimsGaloreTrim.sanitized}) but are clamped here to what the effect accepts, so a
 * stray value can never throw while drawing. {@link #apply} is pure; {@code effect} remembers its answers.
 */
public final class StyleSettings {
	private StyleSettings() {
	}

	/** Effective effects remembered before the memo is dropped and rebuilt. */
	static final int MAX_PLANS = 1024;

	/**
	 * Effective effects by the identity of the style's effect and of the trim's params (null = none), one per
	 * special-or-not: a trim component keeps both instances, so every piece and frame of a trim is answered by two
	 * identity lookups, with the same instance. Dropped on resource reload and when full.
	 */
	private static final Map<StyleEffect, Map<StyleParams, Plan>> PLANS = new IdentityHashMap<>();
	private static int plans;

	private static final class Plan {
		private Optional<StyleEffect> plain;
		private Optional<StyleEffect> special;
	}

	/** The effective effect of a resolved trim; empty if unstyled. */
	public static Optional<StyleEffect> effect(ResolvedTrim trim) {
		return effect(trim.palette(), trim.style(), trim.params());
	}

	/** The effective effect for a palette source, style and params (effect, then preset if special, then params). */
	public static Optional<StyleEffect> effect(PaletteSource source, Optional<Holder<TrimStyle>> style, Optional<StyleParams> params) {
		return style.isEmpty() ? Optional.empty()
			: plan(style.get().value().effect(), SpecialPresets.isSpecial(source, style), params);
	}

	/** The style's effect with only the params applied (no preset): for what presets never touch (looks, overlays). */
	public static Optional<StyleEffect> effect(Optional<Holder<TrimStyle>> style, Optional<StyleParams> params) {
		return style.isEmpty() ? Optional.empty() : plan(style.get().value().effect(), false, params);
	}

	private static synchronized Optional<StyleEffect> plan(StyleEffect own, boolean special, Optional<StyleParams> params) {
		StyleParams key = params.orElse(null);
		Map<StyleParams, Plan> byParams = PLANS.get(own);
		Plan plan = byParams == null ? null : byParams.get(key);
		if (plan == null) {
			if (plans >= MAX_PLANS) {
				clearCache();
			}
			plan = new Plan();
			PLANS.computeIfAbsent(own, e -> new IdentityHashMap<>()).put(key, plan);
			plans++;
		}
		Optional<StyleEffect> known = special ? plan.special : plan.plain;
		if (known == null) {
			known = Optional.of(apply(special ? SpecialPresets.presetSettings(own) : own, params));
			if (special) {
				plan.special = known;
			} else {
				plan.plain = known;
			}
		}
		return known;
	}

	/** Forgets every remembered effective effect (resource reload). */
	public static synchronized void clearCache() {
		PLANS.clear();
		plans = 0;
	}

	/** {@code effect} with {@code params} applied; unchanged for none. */
	public static StyleEffect apply(StyleEffect effect, Optional<StyleParams> params) {
		return params.isEmpty() || params.get().values().isEmpty() ? effect : apply(effect, params.get());
	}

	/** {@code effect} with each explicitly set param replacing its field. */
	public static StyleEffect apply(StyleEffect effect, StyleParams p) {
		return switch (effect) {
			// mode "fade" + stops: the color timeline (step 3); "curve": own brightness points (absent = the cosine).
			case StyleEffect.Pulsing e -> new StyleEffect.Pulsing(
				atLeast(integer(p, "period_ticks", e.periodTicks()), 1), e.depth(),
				p.text("past_darkest").map("loop"::equals).orElse(e.loop()),
				integer(p, "smooth", e.smooth() ? 1 : 0) != 0,
				p.text("mode").map("fade"::equals).orElse(e.fade()),
				p.pairs("stops").map(l -> l.stream().map(q -> new StyleEffect.Pulsing.Stop(q.a(), (int) Math.round(q.b()), (int) Math.round(q.c()), (int) Math.round(q.d()))).toList())
					.orElse(e.stops()),
				p.pairs("curve").map(l -> l.stream().map(q -> new StyleEffect.Pulsing.Point(q.a(), q.b())).toList()).orElse(e.curve()),
				word(p, "color_fade", StyleEffect.Pulsing.Interp.values(), e.colorFade()));
			case StyleEffect.Twinkling e -> new StyleEffect.Twinkling(
				(float) clamp(number(p, "sparkles_per_tick", e.sparklesPerTick()), 0.01, StyleEffect.Twinkling.MAX_SPARKLES_PER_TICK),
				Math.clamp(integer(p, "sparkle_ticks", e.sparkleTicks()), 1, StyleEffect.Twinkling.MAX_SPARKLE_TICKS),
				(float) clamp(number(p, "peak", e.peak()), 0.01, 1),
				word(p, "shape", StyleEffect.Twinkling.Shape.values(), e.shape()),
				word(p, "size", StyleEffect.Twinkling.Size.values(), e.size()),
				word(p, "color", StyleEffect.Twinkling.Color.values(), e.color()),
				shade(p, "color_shade", e.colorShade()),
				integer(p, "glow", e.glow() ? 1 : 0) != 0);
			case StyleEffect.Magmatic e -> new StyleEffect.Magmatic(
				word(p, "source", StyleEffect.Magmatic.Source.values(), e.source()),
				(float) clamp(number(p, "speed", e.speed()), 0.01, StyleEffect.Magmatic.MAX_SPEED),
				shade(p, "lightest_shade", e.lightestShade()), shade(p, "darkest_shade", e.darkestShade()));
			case StyleEffect.AnimatedTexture e -> new StyleEffect.AnimatedTexture(e.source(),
				(float) clamp(number(p, "speed", e.speed()), 0.01, StyleEffect.Magmatic.MAX_SPEED),
				Math.clamp(integer(p, "light", e.light()), 0, 15),
				shade(p, "lightest_shade", e.lightestShade()), shade(p, "darkest_shade", e.darkestShade()),
				integer(p, "smoothing", e.smoothing() ? 1 : 0) != 0);
			case StyleEffect.EndPortal e -> new StyleEffect.EndPortal(
				(float) clamp(number(p, "brightness", e.brightness()), 0.01, StyleEffect.EndPortal.MAX_BRIGHTNESS),
				shade(p, "nearest_shade", e.nearestShade()), shade(p, "farthest_shade", e.farthestShade()),
				(float) clamp(number(p, "star_speed", e.starSpeed()), 0.01, StyleEffect.EndPortal.MAX_STAR_SPEED),
				(float) clamp(number(p, "star_scale", e.starScale()), StyleEffect.EndPortal.MIN_STAR_SCALE, StyleEffect.EndPortal.MAX_STAR_SCALE),
				Math.clamp(integer(p, "layer_min", e.layerMin()), 1, StyleEffect.EndPortal.STAR_LAYERS),
				Math.clamp(integer(p, "layer_max", e.layerMax()), 1, StyleEffect.EndPortal.STAR_LAYERS),
				word(p, "anchor", StyleEffect.EndPortal.Anchor.values(), e.anchor()),
				word(p, "background", StyleEffect.EndPortal.Background.values(), e.background()));
			case StyleEffect.Echoing e -> new StyleEffect.Echoing(e.source(),
				(float) atLeast(number(p, "bloom_speed", e.bloomSpeed()), 0.01),
				atLeast(integer(p, "bloom_life", e.bloomLife()), 1),
				(float) clamp(number(p, "breathing_speed", e.breathingSpeed()), 0.01, StyleEffect.Echoing.MAX_BREATHING_SPEED),
				bloomShade(p, e.bloomShade()),
				Math.clamp(integer(p, "idle_pulse_ticks", e.idlePulseTicks()), 0, StyleEffect.Echoing.MAX_IDLE_PULSE_TICKS),
				trigger(p, "bloom_footsteps", StyleEffect.Echoing.FOOTSTEPS, e) | trigger(p, "bloom_sounds", StyleEffect.Echoing.SOUNDS, e)
					| trigger(p, "bloom_attacks", StyleEffect.Echoing.ATTACKS, e) | trigger(p, "bloom_hurt", StyleEffect.Echoing.HURT, e));
			case StyleEffect.Slime e -> new StyleEffect.Slime(
				atLeast(integer(p, "period_ticks", e.periodTicks()), 1),
				(float) atLeast(number(p, "band_px", e.bandPx()), 0.01),
				(float) clamp(number(p, "mix", e.mix()), 0, 1),
				word(p, "shape", StyleEffect.Slime.Shape.values(), e.shape()),
				(float) clamp(number(p, "trim_brightness", e.trimBrightness()), 0, 1),
				word(p, "direction", StyleEffect.Slime.Direction.values(), e.direction()));
		};
	}

	private static double number(StyleParams p, String name, double fallback) {
		return p.number(name).filter(Double::isFinite).orElse(fallback);
	}

	private static int integer(StyleParams p, String name, int fallback) {
		return (int) Math.clamp(Math.round(number(p, name, fallback)), Integer.MIN_VALUE, Integer.MAX_VALUE);
	}

	private static int shade(StyleParams p, String name, int fallback) {
		return Math.clamp(integer(p, name, fallback), 0, 7);
	}

	/** {@code bloom_color} "palette" = {@code bloom_shade}, "lightest" = the near-white tint; absent keeps the effect's. */
	private static int bloomShade(StyleParams p, int fallback) {
		String color = p.text("bloom_color").orElse(null);
		if ("lightest".equals(color)) {
			return StyleEffect.Echoing.LIGHTEST_BLOOM;
		}
		if ("palette".equals(color) || color == null && fallback >= 0) {
			return shade(p, "bloom_shade", Math.max(fallback, 0));
		}
		return StyleEffect.Echoing.LIGHTEST_BLOOM;
	}

	/** One trigger bit: the param if set, else the effect's own. */
	private static int trigger(StyleParams p, String name, int bit, StyleEffect.Echoing e) {
		return integer(p, name, e.triggers(bit) ? 1 : 0) != 0 ? bit : 0;
	}

	private static int atLeast(int v, int min) {
		return Math.max(v, min);
	}

	private static double atLeast(double v, double min) {
		return Math.max(v, min);
	}

	private static double clamp(double v, double min, double max) {
		return Math.clamp(v, min, max);
	}

	private static <E extends Enum<E> & StringRepresentable> E word(StyleParams p, String name, E[] values, E fallback) {
		String text = p.text(name).orElse(null);
		for (E value : values) {
			if (value.getSerializedName().equals(text)) {
				return value;
			}
		}
		return fallback;
	}
}
