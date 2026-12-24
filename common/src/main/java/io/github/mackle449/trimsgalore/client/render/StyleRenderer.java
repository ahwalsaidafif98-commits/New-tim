package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.client.config.TrimsGaloreClientConfig;
import io.github.mackle449.trimsgalore.client.render.overlay.OverlayMask;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingParams;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingMask;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;

/**
 * How a trim style changes the trim layer, without shaders. Glow (a flag on the trim, not a style) only touches the layer's light ({@link Look#glowing});
 * pulsing swaps its palette ({@link #shiftPalette}); twinkling and magmatic (phase 3 step 3) will add an overlay pass driven by the same clock,
 * so they plug in next to {@link Look} rather than into it. Everything but {@link #look(Optional)},
 * {@link #clientTime()} is pure.
 *
 * <p>Time is the client level's game time plus the partial tick, so armor, icons and the dust icon stay in sync.
 *
 * <p>Pulsing is a <b>palette shift</b> and never touches light or color multipliers: the trim is drawn with
 * {@link #shiftPalette} of its palette, so it looks the same in daylight, at night and in the GUI. The shift is
 * quantized to quarter steps, so there is a bounded set of palettes to compute and paint.
 */
public final class StyleRenderer {
	/** Full block and sky light: what trims with glow on draw with. */
	public static final int FULL_BRIGHT = LightCoordsUtil.FULL_BRIGHT;
	/** The highest light level (and quad light emission). */
	public static final int MAX_LIGHT = 15;

	/** Test-only fixed clock (ticks); null = the client level's time. */
	private static volatile Double clockOverride;

	private StyleRenderer() {
	}

	/**
	 * A style's effect on the trim layer at one moment: a color multiplier ({@code -1} = none), how far the layer's
	 * light is raised toward full-bright ({@code glow}, 0 = unchanged, 1 = full-bright), or instead floored at a block
	 * light level ({@code blockFloor}, -1 = not used: animated_texture styles), and whether it changes over time in a
	 * way GUI item renders must redraw for (GUI items are cached unless marked animated).
	 */
	public record Look(int color, float glow, boolean animated, int blockFloor) {
		public static final Look NONE = new Look(-1, 0f, false);

		public Look(int color, float glow, boolean animated) {
			this(color, glow, animated, -1);
		}

		public boolean isNone() {
			return equals(NONE);
		}

		/**
		 * This look with glow on: full-bright light (block and sky 15) on top of the style's own color and animation.
		 * Gateway's block-light floor of 11 gives way to full bright; Magmatic is already full-bright.
		 */
		public Look glowing() {
			return new Look(color, 1f, animated, -1);
		}

		/**
		 * The packed light to draw armor with: with a {@code blockFloor}, block = max(block, floor) and sky unchanged;
		 * otherwise block and sky raised toward 15 by {@code glow}.
		 */
		public int light(int packedLight) {
			if (blockFloor >= 0) {
				return LightCoordsUtil.pack(Math.max(LightCoordsUtil.block(packedLight), blockFloor), LightCoordsUtil.sky(packedLight));
			}
			return raiseLight(packedLight, glow);
		}

		/**
		 * The light emission to bake into item quads: a floor on the block light (the {@code blockFloor}, or
		 * {@code round(glow * 15)}), sky untouched. With a {@code blockFloor} this equals {@link #light} for armor
		 * everywhere; with {@code glow} it matches it only when the surroundings are dark.
		 */
		public int lightEmission() {
			return blockFloor >= 0 ? blockFloor : Math.round(glow * MAX_LIGHT);
		}
	}

	/** Palette shift is quantized to this many steps per palette index (1/4 step), bounding the cached textures. */
	public static final int SHIFT_STEPS_PER_INDEX = 4;
	/**
	 * How far (in palette indices, 0 to {@code depth}) pulsing has slid the palette: 0 at
	 * {@code gameTime % period == 0}, {@code depth} half a period later (a cosine; a straight triangle when {@code smooth} is
	 * off; {@code 8} instead of {@code depth} when looping, the full trip round the palette).
	 */
	public static float shift(StyleEffect.Pulsing effect, long gameTime, float partialTick) {
		double phase = (Math.floorMod(gameTime, effect.periodTicks()) + (double) partialTick) / effect.periodTicks();
		double curve = effect.smooth() ? 0.5 - 0.5 * Math.cos(2 * Math.PI * phase) : 1 - Math.abs(2 * phase - 1);
		return (float) ((effect.loop() ? TrimPalette.SIZE : effect.depth()) * curve);
	}

	/**
	 * Slides a palette toward its darkest color: index {@code i} takes the color at {@code min(7, i + s)}, interpolated
	 * between neighbours in OKLab (alpha linearly). {@code s} is first quantized to 1/4 steps
	 * ({@link #SHIFT_STEPS_PER_INDEX}), so a 7-deep pulse produces only 29 distinct palettes for the texture cache.
	 * {@code s == 0} returns {@code palette} itself.
	 *
	 * <p>No extra darkening: the pulse only slides through the palette's own shades, so a flat palette does not change.
	 */
	public static TrimPalette shiftPalette(TrimPalette palette, float s) {
		return shiftPalette(palette, s, false);
	}

	/**
	 * As {@link #shiftPalette(TrimPalette, float)}; with {@code loop} the slide wraps past the darkest back to shade 0
	 * (modular, {@code s} in 0..8: 8 is a full trip, the palette itself).
	 */
	public static TrimPalette shiftPalette(TrimPalette palette, float s, boolean loop) {
		if (loop) {
			float q = Math.round(Math.clamp(s, 0f, (float) TrimPalette.SIZE) * SHIFT_STEPS_PER_INDEX) / (float) SHIFT_STEPS_PER_INDEX;
			if (q == 0f || q == TrimPalette.SIZE) {
				return palette;
			}
			int[] out = new int[TrimPalette.SIZE];
			for (int i = 0; i < out.length; i++) {
				float x = (i + q) % TrimPalette.SIZE;
				int lo = (int) Math.floor(x);
				out[i] = mix(palette.color(lo), palette.color((lo + 1) % TrimPalette.SIZE), x - lo);
			}
			return TrimPalette.of(out);
		}
		float q = Math.round(Math.clamp(s, 0f, TrimPalette.SIZE - 1f) * SHIFT_STEPS_PER_INDEX) / (float) SHIFT_STEPS_PER_INDEX;
		if (q == 0f) {
			return palette;
		}
		int[] out = new int[TrimPalette.SIZE];
		for (int i = 0; i < out.length; i++) {
			float x = Math.min(TrimPalette.SIZE - 1, i + q);
			int lo = (int) Math.floor(x);
			int hi = Math.min(TrimPalette.SIZE - 1, lo + 1);
			out[i] = mix(palette.color(lo), palette.color(hi), x - lo);
		}
		return TrimPalette.of(out);
	}

	/** {@code a} to {@code b} by {@code t}: OKLab for color, linear for alpha; exactly {@code a} at t = 0. */
	private static int mix(int a, int b, float t) {
		if (t <= 0f || a == b) {
			return a;
		}
		double[] la = oklab(a);
		double[] lb = oklab(b);
		double[] rgb = BlendPaletteResolver.oklabToLinear(
			la[0] + (lb[0] - la[0]) * t, la[1] + (lb[1] - la[1]) * t, la[2] + (lb[2] - la[2]) * t);
		int alpha = Math.round(ARGB.alpha(a) + (ARGB.alpha(b) - ARGB.alpha(a)) * t);
		return ARGB.color(alpha, BlendPaletteResolver.linearToSrgb(rgb[0]), BlendPaletteResolver.linearToSrgb(rgb[1]),
			BlendPaletteResolver.linearToSrgb(rgb[2]));
	}

	private static double[] oklab(int argb) {
		return BlendPaletteResolver.linearToOklab(
			BlendPaletteResolver.srgbToLinear(ARGB.red(argb)),
			BlendPaletteResolver.srgbToLinear(ARGB.green(argb)),
			BlendPaletteResolver.srgbToLinear(ARGB.blue(argb)));
	}

	/**
	 * The palette to draw a trim with now: pulsing slides it ({@link #shift}) on the client clock; any other style or
	 * none returns it unchanged. {@code palette} must already be read as colors (a {@code Ref} included).
	 */
	public static TrimPalette shiftedPalette(Optional<Holder<TrimStyle>> style, TrimPalette palette) {
		return shiftedPalette(style, Optional.empty(), palette);
	}

	/** As {@link #shiftedPalette(Optional, TrimPalette)} with the trim's params (pulsing {@code period_ticks}). */
	public static TrimPalette shiftedPalette(Optional<Holder<TrimStyle>> style, Optional<StyleParams> params, TrimPalette palette) {
		return StyleSettings.effect(style, params).orElse(null) instanceof StyleEffect.Pulsing pulsing ? pulse(pulsing, palette) : palette;
	}

	/**
	 * One Pulsing effect's palette now: the timeline (half-tick steps) or the plain slide, on the client clock;
	 * computed once per step ({@link PulsePalettes}).
	 */
	private static TrimPalette pulse(StyleEffect.Pulsing pulsing, TrimPalette palette) {
		return PulsePalettes.at(pulsing, palette, clientTime(), SpecialPresets::rainbowPulse);
	}

	/** The timeline's time step: half a tick, so a loop has a bounded set of palettes. */
	public static final double RAINBOW_PULSE_STEP = 0.5;

	/**
	 * As {@link #shiftedPalette(Optional, TrimPalette)}, but a special Pulsing trim ({@code source} None on an
	 * {@code special} style; {@code palette} is then its preset palette, {@link SpecialPresets#SPECIAL_PULSING}) pulses
	 * through the preset's timeline ({@link SpecialPresets#specialPulsing}).
	 */
	public static TrimPalette pulsedPalette(Optional<Holder<TrimStyle>> style, PaletteSource source, TrimPalette palette) {
		return pulsedPalette(style, Optional.empty(), source, palette);
	}

	/** As {@link #pulsedPalette(Optional, PaletteSource, TrimPalette)} with the trim's params (applied over the preset). */
	public static TrimPalette pulsedPalette(Optional<Holder<TrimStyle>> style, Optional<StyleParams> params, PaletteSource source,
		TrimPalette palette) {
		return StyleSettings.effect(source, style, params).orElse(null) instanceof StyleEffect.Pulsing pulsing ? pulse(pulsing, palette) : palette;
	}

	/**
	 * The texture key of a trim (or dust icon) that is recolored only by its palette, now: a {@code PulseKey} (one
	 * texture per stream, repainted per step) if its effective effect pulses ({@link #pulsedPalette}), else the plain
	 * palette key. {@code palette} is the trim's palette read as colors.
	 */
	public static CustomTrimTextureCache.TextureKey paletteKey(Identifier base, Optional<Holder<TrimStyle>> style,
		Optional<StyleParams> params, PaletteSource source, TrimPalette palette, CustomTrimTextureCache.Kind kind) {
		return StyleSettings.effect(source, style, params).orElse(null) instanceof StyleEffect.Pulsing pulsing
			? new CustomTrimTextureCache.PulseKey(base, palette, pulsing, kind, pulse(pulsing, palette))
			: new CustomTrimTextureCache.Key(base, palette, kind);
	}

	/** True if the style's effect pulses (palette shift), which GUI item renders must redraw every frame. */
	public static boolean isPulsing(Optional<Holder<TrimStyle>> style) {
		return style.isPresent() && style.get().value().effect() instanceof StyleEffect.Pulsing;
	}

	/** One light component raised toward 15 by {@code glow}: {@code round(c + (15 - c) * glow)}. */
	public static int raiseComponent(int component, float glow) {
		return Math.clamp(Math.round(component + (MAX_LIGHT - component) * Math.clamp(glow, 0f, 1f)), component, MAX_LIGHT);
	}

	/** A packed light with block and sky each raised toward 15 by {@code glow}; unchanged at glow 0. */
	public static int raiseLight(int packedLight, float glow) {
		if (glow <= 0f) {
			return packedLight;
		}
		return LightCoordsUtil.pack(
			raiseComponent(LightCoordsUtil.block(packedLight), glow),
			raiseComponent(LightCoordsUtil.sky(packedLight), glow));
	}

	/**
	 * The look of {@code effect}; an animated_texture whose source can't be loaded draws as the ordinary trim (no glow,
	 * not animated; the load error is logged once by {@link LavaAnimations}).
	 */
	public static Look look(StyleEffect effect) {
		if (effect instanceof StyleEffect.AnimatedTexture texture && LavaAnimations.get(texture.source()).isEmpty()
			|| effect instanceof StyleEffect.Echoing echoing && LavaAnimations.echoing(echoing.source()).isEmpty()) {
			return Look.NONE;
		}
		return designedLook(effect);
	}

	/** The look of {@code effect} assuming its textures load; pulsing is animated but has no light or color change. */
	public static Look designedLook(StyleEffect effect) {
		return switch (effect) {
			case StyleEffect.Pulsing pulsing -> new Look(-1, 0f, true);
			case StyleEffect.Twinkling twinkling -> Look.NONE; // an overlay pass, see overlay()
			// Magmatic recolors the trim texture per lava frame (see LavaTrims) and draws it full-bright; it is
			// animated, so GUI item renders redraw it every frame.
			case StyleEffect.Magmatic magmatic -> new Look(-1, 1f, true);
			// animated_texture (gateway): a floor at its own block light (11 = the portal block), sky unchanged.
			case StyleEffect.AnimatedTexture texture -> new Look(-1, texture.glow(), true, texture.light());
			// end_portal (voided): drawn by its own shader on a per-texel mesh (see VoidedRenderer), animated.
			case StyleEffect.EndPortal endPortal -> new Look(-1, 0f, true);
			// echoing: the lit sculk base takes world light; its specks and blooms are a full-bright overlay (EchoingTrims).
			case StyleEffect.Echoing echoing -> new Look(-1, 0f, true);
			// slime: the trim texture is recolored per phase step (see SlimeTrims); world light as usual, animated.
			case StyleEffect.Slime slime -> new Look(-1, 0f, true);
		};
	}

	/** The look of an optional style ({@link Look#NONE} if unstyled). */
	public static Look look(Optional<Holder<TrimStyle>> style) {
		return style.map(s -> look(s.value().effect())).orElse(Look.NONE);
	}

	/** The look of an optional style, full-bright if {@code glow} (a trim with glow but no style is just full-bright). */
	public static Look look(Optional<Holder<TrimStyle>> style, boolean glow) {
		return look(style, Optional.empty(), glow);
	}

	/**
	 * The look of a styled trim with its params (gateway {@code light}), full-bright if {@code glow}: glow still raises
	 * light to 15 over any style's look.
	 */
	public static Look look(Optional<Holder<TrimStyle>> style, Optional<StyleParams> params, boolean glow) {
		Look look = StyleSettings.effect(style, params).map(StyleRenderer::look).orElse(Look.NONE);
		return glow ? look.glowing() : look;
	}

	/** The time every style shows while trim effects are reduced: a static frame (pulsing at its own palette). */
	public static final double REDUCED_TIME = 0;

	/** Keeps the clock running while a singleplayer pause screen freezes game time ({@link PausableClock}). */
	private static final PausableClock PAUSABLE = new PausableClock();

	/**
	 * The style clock: {@link #REDUCED_TIME} while trim effects are reduced; else the test override; else the client
	 * level's game time plus partial tick, kept running through pause screens (advancement icons animate there), 0
	 * without a level.
	 */
	public static double clientTime() {
		if (reduced()) {
			return REDUCED_TIME;
		}
		Double override = clockOverride;
		if (override != null) {
			return override;
		}
		return pausableTime();
	}

	/** The level's game time plus partial tick through {@link #PAUSABLE}; 0 without a level. */
	private static double pausableTime() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			PAUSABLE.reset();
			return 0;
		}
		double gameTime = minecraft.level.getGameTime() + (double) minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		return PAUSABLE.time(gameTime, minecraft.isPaused(), net.minecraft.util.Util.getNanos());
	}

	/**
	 * Ticks the style clock runs ahead of the level's game time after singleplayer pauses ({@link PausableClock#offset}),
	 * for Voided's shader, which reads vanilla's frozen {@code GameTime}: 0 without a level. Ignores the reduced option
	 * (reduced Voided draws the plain trim) and the test override.
	 */
	public static double pauseOffset() {
		pausableTime();
		return PAUSABLE.offset();
	}

	/** True while the client option "reduce trim effects" is on ({@link TrimsGaloreClientConfig}). */
	public static boolean reduced() {
		return TrimsGaloreClientConfig.reduceEffects();
	}

	/** Pins the style clock to {@code ticks} (null restores the level clock). For client GameTests only. */
	public static void overrideClock(Double ticks) {
		clockOverride = ticks;
	}

	/**
	 * The overlay pass an effect draws over the trim (phase 3 step 3): twinkling computes its sparkles
	 * procedurally ({@link TwinklingMask}); magmatic is added by its own change; pulsing has none
	 * (they only change the trim layer's {@link Look}).
	 */
	public static Optional<OverlayMask> overlay(StyleEffect effect) {
		return switch (effect) {
			// Reduced effects: no sparkles (the trim draws as its palette).
			case StyleEffect.Twinkling twinkling -> reduced() ? Optional.empty() : Optional.of(new TwinklingMask(twinklingParams(twinkling)));
			case StyleEffect.Animated animated -> Optional.empty();
			case StyleEffect.Pulsing pulsing -> Optional.empty();
			case StyleEffect.EndPortal endPortal -> Optional.empty();
			case StyleEffect.Echoing echoing -> Optional.empty(); // full-color overlay frames, see EchoingTrims
			case StyleEffect.Slime slime -> Optional.empty(); // a recolored trim texture, no overlay
		};
	}

	/** The mask numbers of an effective Twinkling effect: rate, length, peak, blink, footprint and glow. */
	public static TwinklingParams twinklingParams(StyleEffect.Twinkling t) {
		return new TwinklingParams(t.sparklesPerTick(), t.sparkleTicks(), t.peak(), t.shape() == StyleEffect.Twinkling.Shape.BLINK,
			TwinklingParams.Kernel.valueOf(t.size().name()), t.glow());
	}

	/** The overlay of an optional style (empty if unstyled) on a trim with the given palette source. */
	public static Optional<OverlayMask> overlay(PaletteSource source, Optional<Holder<TrimStyle>> style) {
		return overlay(source, style, Optional.empty());
	}

	/** As {@link #overlay(PaletteSource, Optional)} with the trim's params; no palette, so a random or under color draws white-tinted. */
	public static Optional<OverlayMask> overlay(PaletteSource source, Optional<Holder<TrimStyle>> style, Optional<StyleParams> params) {
		return overlay(source, style, params, Optional.empty());
	}

	/**
	 * The overlay of a styled trim with its effective settings ({@link StyleSettings#effect(PaletteSource, Optional,
	 * Optional)}) and its palette read as colors (what {@code random} and {@code under} sparkle colors need).
	 */
	public static Optional<OverlayMask> overlay(PaletteSource source, Optional<Holder<TrimStyle>> style, Optional<StyleParams> params,
		Optional<TrimPalette> palette) {
		Optional<StyleEffect> effect = StyleSettings.effect(source, style, params);
		Optional<OverlayMask> mask = effect.flatMap(StyleRenderer::overlay);
		if (!(effect.orElse(null) instanceof StyleEffect.Twinkling twinkling) || !(mask.orElse(null) instanceof TwinklingMask plain)) {
			return mask;
		}
		return switch (twinkling.color()) {
			case RANDOM -> palette.<OverlayMask>map(p -> new TwinklingMask(plain.params(), liftedPalette(p))).or(() -> mask);
			case UNDER -> palette.<OverlayMask>map(p -> TwinklingMask.under(plain.params(), liftedPalette(p))).or(() -> mask);
			default -> mask;
		};
	}

	/** Lifted palettes by source palette: sparkle colors are asked for on every random or under draw. */
	private static final java.util.Map<TrimPalette, TrimPalette> LIFTED = new java.util.LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(java.util.Map.Entry<TrimPalette, TrimPalette> eldest) {
			return size() > 64;
		}
	};

	/** Every shade of a palette lifted halfway to white ({@link #liftSparkle}); memoized. Render thread only. */
	public static TrimPalette liftedPalette(TrimPalette palette) {
		return LIFTED.computeIfAbsent(palette, StyleRenderer::lift);
	}

	private static TrimPalette lift(TrimPalette palette) {
		int[] out = new int[TrimPalette.SIZE];
		for (int k = 0; k < out.length; k++) {
			out[k] = liftSparkle(palette.color(k));
		}
		return TrimPalette.of(out);
	}

	/** How far a sparkle's color is moved to white in OKLab lightness (user, 2026-11-15; fixed, not a setting). */
	public static final double SPARKLE_LIFT = 0.5;

	/** A sparkle color moved halfway to white: {@code L' = L + (1 - L) * 0.5}, a and b unchanged, linear channels clamped. */
	public static int liftSparkle(int argb) {
		double[] lab = SpecialPresets.oklab(argb);
		return ARGB.opaque(SpecialPresets.fromOklab(lab[0] + (1 - lab[0]) * SPARKLE_LIFT, lab[1], lab[2]));
	}

	/**
	 * The opaque vertex color an effect's overlay is tinted with: twinkling uses the palette's lightest shade
	 * ({@link #lightestShade}) lifted halfway to white ({@link #liftSparkle}); other overlays (magmatic) use palette index 0.
	 */
	public static int overlayTint(StyleEffect effect, TrimPalette palette) {
		if (effect instanceof StyleEffect.Twinkling twinkling) {
			return switch (twinkling.color()) {
				case LIGHTEST -> liftSparkle(lightestShade(palette));
				case PALETTE -> liftSparkle(palette.color(twinkling.colorShade()));
				// white is white (the lift keeps it); random and under frames carry their own colors and are drawn untinted
				case WHITE, RANDOM, UNDER -> 0xFFFFFFFF;
			};
		}
		return ARGB.opaque(palette.color(0));
	}

	/** The palette color with the highest OKLab lightness (the first of the 8 on ties). */
	public static int lightestShade(TrimPalette palette) {
		int best = palette.color(0);
		double bestL = lightness(best);
		for (int i = 1; i < 8; i++) {
			double l = lightness(palette.color(i));
			if (l > bestL) {
				best = palette.color(i);
				bestL = l;
			}
		}
		return best;
	}

	private static double lightness(int argb) {
		return BlendPaletteResolver.linearToOklab(
			BlendPaletteResolver.srgbToLinear(ARGB.red(argb)),
			BlendPaletteResolver.srgbToLinear(ARGB.green(argb)),
			BlendPaletteResolver.srgbToLinear(ARGB.blue(argb)))[0];
	}
}
