package io.github.mackle449.trimsgalore.trim;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.TrimsGalore;
import java.util.Arrays;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;

/**
 * What a trim style does. Effects are code; the numbers are data (see {@link TrimStyle}). Serialized as an object
 * with a {@code "type"} id plus the effect's own fields, all of which are optional and default as documented.
 * Phase 3 step 1 only defines and validates them; nothing renders them yet.
 */
public sealed interface StyleEffect {
	Kind kind();

	/**
	 * True if the effect has a special preset (client {@code SpecialPresets}: a palette reproducing the style's own
	 * look plus its settings) to draw a trim with no palette ({@link PaletteSource.None}); a style may set
	 * {@code "special": true} only on such an effect.
	 */
	default boolean supportsSpecial() {
		return false;
	}

	/**
	 * An effect that recolors the trim texture every frame from a vanilla animated texture (read at runtime, never
	 * copied): value = the texture's luminance, shade from the trim's palette. Magmatic and animated_texture (gateway) share all of the
	 * machinery ({@code LavaAnimations}, {@code LavaTrims}, {@code LavaShading}); they differ in these four answers.
	 */
	sealed interface Animated extends StyleEffect {
		/** The animated texture id ({@code assets/<ns>/textures/<path>.png} plus its {@code .mcmeta}). */
		Identifier texture();

		/** Time multiplier (1 = the texture's own pace). */
		float speed();

		/** How far the light is raised toward 15 (1 = full-bright, 11/15 = block light 11). */
		float glow();

		/** The palette shade of the brightest texels (0-7). */
		int lightestShade();

		/** The palette shade of the darkest texels (0-7); below {@link #lightestShade} inverts the swirl. */
		int darkestShade();

		/** True if source frames cross-fade in sub-steps (false = each frame is shown as it is). */
		boolean smoothing();

		@Override
		default boolean supportsSpecial() {
			return true;
		}
	}

	/**
	 * Pulsing never touches light: the trim's palette slides. Brighter shades move down toward the darkest color
	 * (index 7) by up to {@code depth} palette steps and back up over {@code periodTicks}. {@code loop} (tuner
	 * {@code past_darkest}) wraps past shade 7 back to shade 0 through all 8 shades (the slide is then {@code 8 x} the
	 * curve, not {@code depth x}); {@code smooth} false (tuner {@code smooth} 0) draws the curve as straight lines.
	 *
	 * <p>Tuner timeline (Dust Tuner step 3, workbench {@code TU.adv}): {@code curve} = brightness points (u in [0, 1),
	 * value -1..0; empty = the standard cosine, points (0, 0) and (0.5, -1)); {@code fade} (mode "fade", workbench
	 * "colors") with {@code stops} (u, palette shade) fades the whole trim between the stops' colors, each shaded with
	 * a generated 8-shade ramp, {@code colorFade} the interpolation between stops. All optional in JSON (old files decode).
	 */
	record Pulsing(int periodTicks, float depth, boolean loop, boolean smooth, boolean fade, List<Stop> stops, List<Point> curve,
		Interp colorFade) implements StyleEffect {
		public static final int DEFAULT_PERIOD_TICKS = 40;
		public static final float DEFAULT_DEPTH = 7.0f;
		public static final float MAX_DEPTH = 7.0f;
		/** Most color stops and most curve points (the workbench's server limit). */
		public static final int MAX_POINTS = 16;
		/** The largest u a stop or point may have (the workbench's {@code uOf}). */
		public static final double MAX_U = 0.999;

		/** A color stop: at loop fraction {@code u} the trim shows palette shade {@code shade}'s color. */
		public record Stop(double u, int shade, int con, int bri) {
			/** Contrast and brightness steps run -20..20 (workbench {@code rampAdj}); 0 / 0 = the plain ramp. */
			public static final int MAX_ADJUST = 20;

			/** {@code [u, shade]}, or {@code [u, shade, con, bri]}: old stops without the last two decode to 0 / 0. */
			public static final Codec<Stop> CODEC = Codec.DOUBLE.listOf(2, 4).xmap(
				v -> new Stop(v.get(0), (int) Math.round(v.get(1)), v.size() > 2 ? (int) Math.round(v.get(2)) : 0,
					v.size() > 3 ? (int) Math.round(v.get(3)) : 0),
				s -> s.con == 0 && s.bri == 0 ? List.of(s.u, (double) s.shade) : List.of(s.u, (double) s.shade, (double) s.con, (double) s.bri));

			public Stop(double u, int shade) {
				this(u, shade, 0, 0);
			}

			public Stop {
				u = Double.isFinite(u) ? Math.clamp(u, 0, MAX_U) : 0;
				shade = Math.clamp(shade, 0, 7);
				con = Math.clamp(con, -MAX_ADJUST, MAX_ADJUST);
				bri = Math.clamp(bri, -MAX_ADJUST, MAX_ADJUST);
			}
		}

		/** A brightness point: at loop fraction {@code u} the curve is {@code value} (0 = as is, -1 = darkest). */
		public record Point(double u, double value) {
			public static final Codec<Point> CODEC = Codec.DOUBLE.listOf(2, 2).xmap(
				v -> new Point(v.get(0), v.get(1)), p -> List.of(p.u, p.value));

			public Point {
				u = Double.isFinite(u) ? Math.clamp(u, 0, MAX_U) : 0;
				value = Double.isFinite(value) ? Math.clamp(value, -1, 0) : 0;
			}
		}

		/** How the timeline moves between two stops or points ({@code advSeg}). */
		public enum Interp implements StringRepresentable {
			STEP("step"),
			LINEAR("linear"),
			SMOOTH("smooth");

			public static final Codec<Interp> CODEC = StringRepresentable.fromEnum(Interp::values);

			private final String name;

			Interp(String name) {
				this.name = name;
			}

			@Override
			public String getSerializedName() {
				return name;
			}

			/** The eased fraction for a linear fraction {@code f} in [0, 1]. */
			public double ease(double f) {
				return switch (this) {
					case STEP -> 0;
					case LINEAR -> f;
					case SMOOTH -> 0.5 - 0.5 * Math.cos(Math.PI * f);
				};
			}
		}

		/** The workbench's default color fade ({@code ADV_BASE.cinterp}). */
		public static final Interp DEFAULT_COLOR_FADE = Interp.STEP;

		public static final MapCodec<Pulsing> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			ExtraCodecs.POSITIVE_INT.optionalFieldOf("period_ticks", DEFAULT_PERIOD_TICKS).forGetter(Pulsing::periodTicks),
			Codec.FLOAT.validate(v -> validDepth(v)
				? DataResult.success(v)
				: DataResult.error(() -> "depth must be in (0, " + MAX_DEPTH + "], got " + v))
				.optionalFieldOf("depth", DEFAULT_DEPTH).forGetter(Pulsing::depth),
			Codec.STRING.optionalFieldOf("past_darkest", "hold").forGetter(p -> p.loop ? "loop" : "hold"),
			Codec.BOOL.optionalFieldOf("smooth", true).forGetter(Pulsing::smooth),
			Codec.STRING.optionalFieldOf("mode", "slide").forGetter(p -> p.fade ? "fade" : "slide"),
			Stop.CODEC.sizeLimitedListOf(MAX_POINTS).optionalFieldOf("stops", List.of()).forGetter(Pulsing::stops),
			Point.CODEC.sizeLimitedListOf(MAX_POINTS).optionalFieldOf("curve", List.of()).forGetter(Pulsing::curve),
			Interp.CODEC.optionalFieldOf("color_fade", DEFAULT_COLOR_FADE).forGetter(Pulsing::colorFade)
		).apply(i, (period, depth, past, smooth, mode, stops, curve, fade) ->
			new Pulsing(period, depth, "loop".equals(past), smooth, "fade".equals(mode), stops, curve, fade)));

		/** Past the darkest shade the palette holds (standard); the cosine curve (standard). */
		public Pulsing(int periodTicks, float depth) {
			this(periodTicks, depth, false, true);
		}

		/** Slide mode, the standard curve. */
		public Pulsing(int periodTicks, float depth, boolean loop, boolean smooth) {
			this(periodTicks, depth, loop, smooth, false, List.of(), List.of(), DEFAULT_COLOR_FADE);
		}

		public Pulsing {
			require(periodTicks > 0, "period_ticks must be > 0, got " + periodTicks);
			require(validDepth(depth), "depth must be in (0, " + MAX_DEPTH + "], got " + depth);
			require(colorFade != null, "color_fade must be set");
			stops = sortedByU(stops, Stop::u);
			curve = sortedByU(curve, Point::u);
		}

		private static <T> List<T> sortedByU(List<T> list, java.util.function.ToDoubleFunction<T> u) {
			List<T> out = new java.util.ArrayList<>(list.subList(0, Math.min(list.size(), MAX_POINTS)));
			out.sort(java.util.Comparator.comparingDouble(u)); // stable: equal u keep their order
			return List.copyOf(out);
		}

		private static boolean validDepth(float depth) {
			return depth > 0 && depth <= MAX_DEPTH;
		}

		/** True if the whole trim fades between stop colors (mode fade with at least one stop). */
		public boolean fadesColors() {
			return fade && !stops.isEmpty();
		}

		/** True if the timeline differs from the standard slide curve (own points or fading colors). */
		public boolean usesTimeline() {
			return fadesColors() || !curve.isEmpty();
		}

		/** Special = a preset: the rainbow pulse (client {@code RainbowPulse}), each pulse coming back as the next color. */
		@Override
		public boolean supportsSpecial() {
			return true;
		}

		@Override
		public Kind kind() {
			return Kind.PULSING;
		}
	}

	/**
	 * Random pixels sparkle, computed at runtime and never repeating: every sparkle lands on a new random spot
	 * (seeded by position and cycle number). {@code sparklesPerTick} is how many new sparkle centres start per tick
	 * per 16x16 texels, {@code sparkleTicks} how long one sparkle lasts. Both are optional in JSON. A sparkle is drawn
	 * in the palette's lightest shade, lifted halfway to white.
	 */
	record Twinkling(float sparklesPerTick, int sparkleTicks, float peak, Shape shape, Size size, Color color, int colorShade,
		boolean glow) implements StyleEffect {
		/** The sparkle's curve over its length: {@code smooth} sin^2, {@code blink} constant at the peak. */
		public enum Shape implements StringRepresentable {
			SMOOTH("smooth"),
			BLINK("blink");

			private final String name;

			Shape(String name) {
				this.name = name;
			}

			@Override
			public String getSerializedName() {
				return name;
			}
		}

		/** The sparkle's footprint: one pixel, the soft 3x3 halo (standard), a cross, or a big round bloom. */
		public enum Size implements StringRepresentable {
			PIXEL("pixel"),
			HALO("halo"),
			CROSS("cross"),
			BLOOM("bloom");

			private final String name;

			Size(String name) {
				this.name = name;
			}

			@Override
			public String getSerializedName() {
				return name;
			}
		}

		/**
		 * The sparkle color before the fixed lift to white: the palette's {@code lightest} shade (standard), the
		 * {@code palette} shade {@code color_shade}, a {@code random} shade per sparkle, the shade {@code under} the sparkle's
		 * texel, or pure {@code white}.
		 */
		public enum Color implements StringRepresentable {
			LIGHTEST("lightest"),
			PALETTE("palette"),
			RANDOM("random"),
			UNDER("under"),
			WHITE("white");

			private final String name;

			Color(String name) {
				this.name = name;
			}

			@Override
			public String getSerializedName() {
				return name;
			}
		}

		/**
		 * The old committed loop's rate: per texel and 8-tick slot a sparkle fired with chance 0.25 x 4 / 3 = 1/3, so
		 * 1/24 per texel per tick = 256/24 = 32/3 per 16x16 texels per tick.
		 */
		public static final float DEFAULT_SPARKLES_PER_TICK = 32f / 3f;
		/** 4 frames x 2 ticks, the length of the sparkle in the old committed loop. */
		public static final int DEFAULT_SPARKLE_TICKS = 8;
		public static final float MAX_SPARKLES_PER_TICK = 256f;
		public static final int MAX_SPARKLE_TICKS = 200;
		/** The intensity every sparkle reaches (in (0, 1]). */
		public static final float DEFAULT_PEAK = 1.0f;

		public static final MapCodec<Twinkling> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.FLOAT.validate(v -> validRate(v)
				? DataResult.success(v)
				: DataResult.error(() -> "sparkles_per_tick must be in (0, " + MAX_SPARKLES_PER_TICK + "], got " + v))
				.optionalFieldOf("sparkles_per_tick", DEFAULT_SPARKLES_PER_TICK).forGetter(Twinkling::sparklesPerTick),
			Codec.INT.validate(v -> validSparkleTicks(v)
				? DataResult.success(v)
				: DataResult.error(() -> "sparkle_ticks must be in [1, " + MAX_SPARKLE_TICKS + "], got " + v))
				.optionalFieldOf("sparkle_ticks", DEFAULT_SPARKLE_TICKS).forGetter(Twinkling::sparkleTicks),
			Codec.FLOAT.validate(v -> validPeak(v)
				? DataResult.success(v)
				: DataResult.error(() -> "peak must be in (0, 1], got " + v))
				.optionalFieldOf("peak", DEFAULT_PEAK).forGetter(Twinkling::peak)
		).apply(i, Twinkling::new));

		/** Standard look (smooth, halo, lightest shade, full-bright) at the given rate, length and peak. */
		public Twinkling(float sparklesPerTick, int sparkleTicks, float peak) {
			this(sparklesPerTick, sparkleTicks, peak, Shape.SMOOTH, Size.HALO, Color.LIGHTEST, 0, true);
		}

		public Twinkling {
			require(shape != null && size != null && color != null, "shape, size and color must be set");
			require(colorShade >= 0 && colorShade <= 7, "color_shade must be 0-7, got " + colorShade);
			require(validRate(sparklesPerTick), "sparkles_per_tick must be in (0, " + MAX_SPARKLES_PER_TICK + "], got " + sparklesPerTick);
			require(validSparkleTicks(sparkleTicks), "sparkle_ticks must be in [1, " + MAX_SPARKLE_TICKS + "], got " + sparkleTicks);
			require(validPeak(peak), "peak must be in (0, 1], got " + peak);
		}

		/** The given rate and length at the default peak. */
		public Twinkling(float sparklesPerTick, int sparkleTicks) {
			this(sparklesPerTick, sparkleTicks, DEFAULT_PEAK);
		}

		/** The defaults. */
		public Twinkling() {
			this(DEFAULT_SPARKLES_PER_TICK, DEFAULT_SPARKLE_TICKS);
		}

		private static boolean validPeak(float peak) {
			return peak > 0 && peak <= 1;
		}

		/** Special = the opal preset (client {@code SpecialPresets}): random opal shade per sparkle. */
		@Override
		public boolean supportsSpecial() {
			return true;
		}

		private static boolean validRate(float rate) {
			return rate > 0 && rate <= MAX_SPARKLES_PER_TICK;
		}

		private static boolean validSparkleTicks(int ticks) {
			return ticks >= 1 && ticks <= MAX_SPARKLE_TICKS;
		}

		@Override
		public Kind kind() {
			return Kind.TWINKLING;
		}
	}

	/**
	 * The trim itself becomes flowing lava: vanilla's animated lava texture, read at runtime, drives the trim's
	 * shading (a glowing crack): bright lava = palette shade 0, dark lava = shade 5. {@code source} picks the texture,
	 * {@code speed} multiplies time (1 = vanilla pace). Special = a preset palette taken from the lava's own colors by
	 * brightness, shaded over the whole palette (0 to 7).
	 */
	record Magmatic(Source source, float speed, int lightestShade, int darkestShade) implements Animated {
		public static final Source DEFAULT_SOURCE = Source.FLOW;
		public static final float DEFAULT_SPEED = 1.0f;
		public static final float MAX_SPEED = 16.0f;
		/** Standard shades: the brightest lava is shade 0, the darkest 5 (never quite the darkest). */
		public static final int DEFAULT_LIGHTEST_SHADE = 0;
		public static final int DEFAULT_DARKEST_SHADE = 5;

		/** The lava texture: {@code flow} = {@code minecraft:block/lava_flow}, {@code still} = {@code lava_still}. */
		public enum Source implements StringRepresentable {
			FLOW("flow", Identifier.withDefaultNamespace("block/lava_flow")),
			STILL("still", Identifier.withDefaultNamespace("block/lava_still"));

			public static final Codec<Source> CODEC = StringRepresentable.fromEnum(Source::values);

			private final String name;
			private final Identifier texture;

			Source(String name, Identifier texture) {
				this.name = name;
				this.texture = texture;
			}

			@Override
			public String getSerializedName() {
				return name;
			}

			/** The animated texture id ({@code assets/<ns>/textures/<path>.png} plus its {@code .mcmeta}). */
			public Identifier texture() {
				return texture;
			}
		}

		public static final MapCodec<Magmatic> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Source.CODEC.optionalFieldOf("source", DEFAULT_SOURCE).forGetter(Magmatic::source),
			Codec.FLOAT.validate(v -> validSpeed(v)
				? DataResult.success(v)
				: DataResult.error(() -> "speed must be in (0, " + MAX_SPEED + "], got " + v))
				.optionalFieldOf("speed", DEFAULT_SPEED).forGetter(Magmatic::speed),
			Codec.intRange(0, 7).optionalFieldOf("lightest_shade", DEFAULT_LIGHTEST_SHADE).forGetter(Magmatic::lightestShade),
			Codec.intRange(0, 7).optionalFieldOf("darkest_shade", DEFAULT_DARKEST_SHADE).forGetter(Magmatic::darkestShade)
		).apply(i, Magmatic::new));

		public Magmatic {
			require(source != null, "source must be set");
			require(validSpeed(speed), "speed must be in (0, " + MAX_SPEED + "], got " + speed);
			require(lightestShade >= 0 && lightestShade <= 7, "lightest_shade must be 0-7, got " + lightestShade);
			require(darkestShade >= 0 && darkestShade <= 7, "darkest_shade must be 0-7, got " + darkestShade);
		}

		/** The given lava and speed at the standard shades (0 and 5). */
		public Magmatic(Source source, float speed) {
			this(source, speed, DEFAULT_LIGHTEST_SHADE, DEFAULT_DARKEST_SHADE);
		}

		/** The defaults: {@code lava_flow} at vanilla speed. */
		public Magmatic() {
			this(DEFAULT_SOURCE, DEFAULT_SPEED);
		}

		@Override
		public boolean smoothing() {
			return true;
		}

		static boolean validSpeed(float speed) {
			return speed > 0 && speed <= MAX_SPEED;
		}

		@Override
		public Identifier texture() {
			return source.texture();
		}

		@Override
		public float glow() {
			return 1f;
		}

		@Override
		public Kind kind() {
			return Kind.MAGMATIC;
		}
	}

	/**
	 * The general animated-texture effect: the trim texture is recolored every frame from any animated texture
	 * ({@code source}, read at runtime, never copied): value = the texture's luminance, shade from the trim's palette
	 * in OKLab, the trim's own shades ignored. {@code light} is the block light the trim glows at (0-15, default 15);
	 * {@code speed} multiplies time. Gateway (the nether portal) is this effect as data: {@code block/nether_portal},
	 * light 11, shading over the whole palette (lightest 0, darkest 7). Special = a preset palette taken from the
	 * texture's own colors by brightness. Like {@link Magmatic} it is palette shades only.
	 */
	record AnimatedTexture(Identifier source, float speed, int light, int lightestShade, int darkestShade, boolean smoothing)
		implements Animated {
		public static final int DEFAULT_LIGHT = 15;
		/** Standard shades: the whole palette (brightest swirl 0, darkest 7), cross-fading on. */
		public static final int DEFAULT_LIGHTEST_SHADE = 0;
		public static final int DEFAULT_DARKEST_SHADE = 7;

		public static final MapCodec<AnimatedTexture> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Identifier.CODEC.fieldOf("source").forGetter(AnimatedTexture::source),
			Codec.FLOAT.validate(v -> Magmatic.validSpeed(v)
				? DataResult.success(v)
				: DataResult.error(() -> "speed must be in (0, " + Magmatic.MAX_SPEED + "], got " + v))
				.optionalFieldOf("speed", Magmatic.DEFAULT_SPEED).forGetter(AnimatedTexture::speed),
			Codec.intRange(0, 15).optionalFieldOf("light", DEFAULT_LIGHT).forGetter(AnimatedTexture::light),
			Codec.intRange(0, 7).optionalFieldOf("lightest_shade", DEFAULT_LIGHTEST_SHADE).forGetter(AnimatedTexture::lightestShade),
			Codec.intRange(0, 7).optionalFieldOf("darkest_shade", DEFAULT_DARKEST_SHADE).forGetter(AnimatedTexture::darkestShade),
			Codec.BOOL.optionalFieldOf("smoothing", true).forGetter(AnimatedTexture::smoothing)
		).apply(i, AnimatedTexture::new));

		public AnimatedTexture {
			require(source != null, "source must be set");
			require(Magmatic.validSpeed(speed), "speed must be in (0, " + Magmatic.MAX_SPEED + "], got " + speed);
			require(light >= 0 && light <= 15, "light must be 0-15, got " + light);
			require(lightestShade >= 0 && lightestShade <= 7, "lightest_shade must be 0-7, got " + lightestShade);
			require(darkestShade >= 0 && darkestShade <= 7, "darkest_shade must be 0-7, got " + darkestShade);
		}

		/** The standard shades (0 and 7) with cross-fading on. */
		public AnimatedTexture(Identifier source, float speed, int light) {
			this(source, speed, light, DEFAULT_LIGHTEST_SHADE, DEFAULT_DARKEST_SHADE, true);
		}

		@Override
		public Identifier texture() {
			return source;
		}

		@Override
		public float glow() {
			return light / 15f;
		}

		@Override
		public Kind kind() {
			return Kind.ANIMATED_TEXTURE;
		}
	}

	/**
	 * The end portal's starry sky (Voided): every trim texel shows vanilla's {@code end_portal} shader (read at
	 * runtime), its 16 layer colors replaced by palette shades scaled to vanilla's peak channel per layer, times
	 * {@code brightness} (default 2, up to 8). Special = a preset palette of vanilla's own layer colors at brightness 1
	 * on the {@code end_sky} background (client {@code SpecialPresets}). Screen-fixed, ignores world light, the trim's
	 * own shades ignored.
	 */
	record EndPortal(float brightness, int nearestShade, int farthestShade, float starSpeed, float starScale, int layerMin,
		int layerMax, Anchor anchor, Background background)
		implements StyleEffect {
		/**
		 * What shows behind the stars (tinted by the farthest layer's color): {@code sky} (standard: vanilla's end sky in
		 * gray, so the palette alone sets the hue) or {@code end_sky} (vanilla's own colored end sky, the special preset's).
		 * The ordinal rides in the client's color strip ({@code VoidedColors}): add new kinds at the end.
		 */
		public enum Background implements StringRepresentable {
			SKY("sky"),
			END_SKY("end_sky");

			public static final Codec<Background> CODEC = StringRepresentable.fromEnum(Background::values);

			private final String name;

			Background(String name) {
				this.name = name;
			}

			@Override
			public String getSerializedName() {
				return name;
			}
		}


		/** What the stars hold still against: the {@code screen} (vanilla's portal, standard) or the {@code armor} piece. */
		public enum Anchor implements StringRepresentable {
			SCREEN("screen"),
			ARMOR("armor");

			private final String name;

			Anchor(String name) {
				this.name = name;
			}

			@Override
			public String getSerializedName() {
				return name;
			}
		}

		/** Vanilla speed (1x GameTime). */
		public static final float DEFAULT_STAR_SPEED = 1.0f;
		public static final float MAX_STAR_SPEED = 8.0f;
		/** Star scale: 1 = vanilla's size; above 1 the stars are drawn bigger. */
		public static final float DEFAULT_STAR_SCALE = 1.0f;
		public static final float MIN_STAR_SCALE = 0.25f;
		public static final float MAX_STAR_SCALE = 8.0f;
		/** Vanilla's 15 star layers; the drawn range is {@code layerMin}-{@code layerMax} (min above max shows only the sky). */
		public static final int STAR_LAYERS = 15;
		public static final int DEFAULT_LAYER_MIN = 1;
		public static final int DEFAULT_LAYER_MAX = STAR_LAYERS;

		public static final float DEFAULT_BRIGHTNESS = 2.0f;
		public static final float MAX_BRIGHTNESS = 8.0f;
		/** Standard layer shades: the nearest layer takes shade 0, the farthest shade 7. */
		public static final int DEFAULT_NEAREST_SHADE = 0;
		public static final int DEFAULT_FARTHEST_SHADE = 7;

		public static final MapCodec<EndPortal> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.FLOAT.validate(v -> validBrightness(v)
				? DataResult.success(v)
				: DataResult.error(() -> "brightness must be in (0, " + MAX_BRIGHTNESS + "], got " + v))
				.optionalFieldOf("brightness", DEFAULT_BRIGHTNESS).forGetter(EndPortal::brightness),
			Codec.intRange(0, 7).optionalFieldOf("nearest_shade", DEFAULT_NEAREST_SHADE).forGetter(EndPortal::nearestShade),
			Codec.intRange(0, 7).optionalFieldOf("farthest_shade", DEFAULT_FARTHEST_SHADE).forGetter(EndPortal::farthestShade),
			Background.CODEC.optionalFieldOf("background", Background.SKY).forGetter(EndPortal::background)
		).apply(i, EndPortal::new));

		public EndPortal {
			require(starSpeed > 0 && starSpeed <= MAX_STAR_SPEED, "star_speed must be in (0, " + MAX_STAR_SPEED + "], got " + starSpeed);
			require(starScale >= MIN_STAR_SCALE && starScale <= MAX_STAR_SCALE,
				"star_scale must be in [" + MIN_STAR_SCALE + ", " + MAX_STAR_SCALE + "], got " + starScale);
			require(layerMin >= 1 && layerMin <= STAR_LAYERS, "layer_min must be 1-" + STAR_LAYERS + ", got " + layerMin);
			require(layerMax >= 1 && layerMax <= STAR_LAYERS, "layer_max must be 1-" + STAR_LAYERS + ", got " + layerMax);
			require(anchor != null, "anchor must be set");
			require(background != null, "background must be set");
			require(validBrightness(brightness), "brightness must be in (0, " + MAX_BRIGHTNESS + "], got " + brightness);
			require(nearestShade >= 0 && nearestShade <= 7, "nearest_shade must be 0-7, got " + nearestShade);
			require(farthestShade >= 0 && farthestShade <= 7, "farthest_shade must be 0-7, got " + farthestShade);
		}

		/** The given brightness, layer shades and background at vanilla speed and scale, all layers, anchored to the screen. */
		public EndPortal(float brightness, int nearestShade, int farthestShade, Background background) {
			this(brightness, nearestShade, farthestShade, DEFAULT_STAR_SPEED, DEFAULT_STAR_SCALE, DEFAULT_LAYER_MIN,
				DEFAULT_LAYER_MAX, Anchor.SCREEN, background);
		}

		/** As above on the standard {@code sky} background. */
		public EndPortal(float brightness, int nearestShade, int farthestShade) {
			this(brightness, nearestShade, farthestShade, Background.SKY);
		}

		/** The given brightness at the standard layer shades (0 nearest, 7 farthest). */
		public EndPortal(float brightness) {
			this(brightness, DEFAULT_NEAREST_SHADE, DEFAULT_FARTHEST_SHADE);
		}

		/** The default brightness (2, user 2026-11-14). */
		public EndPortal() {
			this(DEFAULT_BRIGHTNESS);
		}

		private static boolean validBrightness(float brightness) {
			return brightness > 0 && brightness <= MAX_BRIGHTNESS;
		}

		@Override
		public boolean supportsSpecial() {
			return true;
		}

		@Override
		public Kind kind() {
			return Kind.END_PORTAL;
		}
	}

	/**
	 * Living sculk (Echoing): the trim shows a vanilla animated texture ({@code source}, default {@code block/sculk},
	 * read at runtime, never copied) whose distinct colors, ranked by luminance (lightest first), map one for one onto
	 * the palette's shades; the trim's own shades are ignored. Light specks glow full-bright and nearby sounds set off
	 * client-side blooms (looks only). Special = a preset palette of the texture's own 8 colors.
	 */
	record Echoing(Identifier source, float bloomSpeed, int bloomLife, float breathingSpeed, int bloomShade, int idlePulseTicks,
		int triggers) implements StyleEffect {
		/** Trigger bits of {@link #triggers}: the wearer's/heard footsteps, other sounds, the wearer's attacks, the wearer getting hurt. */
		public static final int FOOTSTEPS = 1, SOUNDS = 2, ATTACKS = 4, HURT = 8, ALL_TRIGGERS = 15;
		/** Breathing speed relative to vanilla sculk's own frame rate (standard, user 2026-11-12: twice). */
		public static final float DEFAULT_BREATHING_SPEED = 2.0f;
		public static final float MAX_BREATHING_SPEED = 8.0f;
		/** Bloom color: the near-white tint of the lightest shade (standard); 0-7 = that palette shade. */
		public static final int LIGHTEST_BLOOM = -1;
		/** Today's idle echo: every wearer echoes faintly every 80 ticks (0 = off). */
		public static final int DEFAULT_IDLE_PULSE_TICKS = 80;
		public static final int MAX_IDLE_PULSE_TICKS = 1200;

		public static final Identifier DEFAULT_SOURCE = Identifier.withDefaultNamespace("block/sculk");
		/** Bloom ring speed in texels per tick (standard, user 2026-11-20: 0.75). */
		public static final float DEFAULT_BLOOM_SPEED = 0.75f;
		/** Life in ticks of a strength-1 bloom (standard, user 2026-11-20: 110). */
		public static final int DEFAULT_BLOOM_LIFE = 110;

		public static final MapCodec<Echoing> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Identifier.CODEC.optionalFieldOf("source", DEFAULT_SOURCE).forGetter(Echoing::source),
			ExtraCodecs.POSITIVE_FLOAT.optionalFieldOf("bloom_speed", DEFAULT_BLOOM_SPEED).forGetter(Echoing::bloomSpeed),
			ExtraCodecs.POSITIVE_INT.optionalFieldOf("bloom_life", DEFAULT_BLOOM_LIFE).forGetter(Echoing::bloomLife)
		).apply(i, Echoing::new));

		public Echoing {
			require(breathingSpeed > 0 && breathingSpeed <= MAX_BREATHING_SPEED, "breathing_speed must be in (0, " + MAX_BREATHING_SPEED + "], got " + breathingSpeed);
			require(bloomShade >= LIGHTEST_BLOOM && bloomShade <= 7, "bloom shade must be -1 (lightest) or 0-7, got " + bloomShade);
			require(idlePulseTicks >= 0 && idlePulseTicks <= MAX_IDLE_PULSE_TICKS, "idle_pulse_ticks must be 0-" + MAX_IDLE_PULSE_TICKS + ", got " + idlePulseTicks);
			require(triggers >= 0 && triggers <= ALL_TRIGGERS, "triggers must be a 4-bit mask, got " + triggers);
			require(source != null, "source must be set");
			require(bloomSpeed > 0, "bloom_speed must be > 0, got " + bloomSpeed);
			require(bloomLife > 0, "bloom_life must be > 0, got " + bloomLife);
		}

		/** The given texture and bloom settings with standard breathing, bloom color, idle echo and every trigger on. */
		public Echoing(Identifier source, float bloomSpeed, int bloomLife) {
			this(source, bloomSpeed, bloomLife, DEFAULT_BREATHING_SPEED, LIGHTEST_BLOOM, DEFAULT_IDLE_PULSE_TICKS, ALL_TRIGGERS);
		}

		/** The given texture with the standard bloom speed and life. */
		public Echoing(Identifier source) {
			this(source, DEFAULT_BLOOM_SPEED, DEFAULT_BLOOM_LIFE);
		}

		/** True if the trigger bit is on. */
		public boolean triggers(int bit) {
			return (triggers & bit) != 0;
		}

		/** The default: {@code block/sculk}. */
		public Echoing() {
			this(DEFAULT_SOURCE);
		}

		@Override
		public boolean supportsSpecial() {
			return true;
		}

		@Override
		public Kind kind() {
			return Kind.ECHOING;
		}
	}

	/**
	 * Slime: a gradient through the palette scrolls down the wearer's body, head to boots. Shade =
	 * {@code shape(bodyY / band_px - t / period_ticks) * 7} over the palette, mixed with the texel's own shade by
	 * {@code mix} (0 = only the gradient, 1 = no gradient). {@code shape} is the wave ({@code tri} 0..1..0, {@code sine},
	 * {@code saw} 1..0 dark to light). {@code trim_brightness} (0..1) moves each color's OKLab lightness toward the texel's
	 * own shade lightness, so flat palettes still show the trim's shading. No lighting change. Standard style: period 60
	 * ticks (one step per tick), band 24 px, tri, mix 0.3, trim brightness 0. Special = a preset (rainbow, saw, mix 0,
	 * trim brightness 1; client {@code SpecialPresets}).
	 */
	record Slime(int periodTicks, float bandPx, float mix, Shape shape, float trimBrightness, Direction direction)
		implements StyleEffect {
		public static final int DEFAULT_PERIOD_TICKS = 60;
		public static final float DEFAULT_BAND_PX = 24f;
		public static final float DEFAULT_MIX = 0.3f;
		public static final Shape DEFAULT_SHAPE = Shape.TRI;
		public static final float DEFAULT_TRIM_BRIGHTNESS = 0f;
		public static final Direction DEFAULT_DIRECTION = Direction.DOWN;

		/** Which way the gradient travels along the body: {@code down} (head to boots) or {@code up}. */
		public enum Direction implements StringRepresentable {
			DOWN("down"),
			UP("up");

			public static final Codec<Direction> CODEC = StringRepresentable.fromEnum(Direction::values);

			private final String name;

			Direction(String name) {
				this.name = name;
			}

			@Override
			public String getSerializedName() {
				return name;
			}
		}

		/** The wave over one band: {@code tri} 1 - |2p - 1|, {@code sine} 0.5 - 0.5 cos 2 pi p, {@code saw} 1 - p. */
		public enum Shape implements StringRepresentable {
			TRI("tri"),
			SINE("sine"),
			SAW("saw");

			public static final Codec<Shape> CODEC = StringRepresentable.fromEnum(Shape::values);

			private final String name;

			Shape(String name) {
				this.name = name;
			}

			@Override
			public String getSerializedName() {
				return name;
			}

			/** The wave at phase {@code p} in [0, 1): 0..1. */
			public double at(double p) {
				return switch (this) {
					case TRI -> 1 - Math.abs(2 * p - 1);
					case SINE -> 0.5 - 0.5 * Math.cos(2 * Math.PI * p);
					case SAW -> 1 - p;
				};
			}
		}

		public static final MapCodec<Slime> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			ExtraCodecs.POSITIVE_INT.optionalFieldOf("period_ticks", DEFAULT_PERIOD_TICKS).forGetter(Slime::periodTicks),
			ExtraCodecs.POSITIVE_FLOAT.optionalFieldOf("band_px", DEFAULT_BAND_PX).forGetter(Slime::bandPx),
			Codec.FLOAT.optionalFieldOf("mix", DEFAULT_MIX).forGetter(Slime::mix),
			Shape.CODEC.optionalFieldOf("shape", DEFAULT_SHAPE).forGetter(Slime::shape),
			Codec.floatRange(0f, 1f).optionalFieldOf("trim_brightness", DEFAULT_TRIM_BRIGHTNESS).forGetter(Slime::trimBrightness),
			Direction.CODEC.optionalFieldOf("direction", DEFAULT_DIRECTION).forGetter(Slime::direction)
		).apply(i, Slime::new));

		public Slime {
			require(periodTicks > 0, "period_ticks must be > 0, got " + periodTicks);
			require(bandPx > 0, "band_px must be > 0, got " + bandPx);
			require(mix >= 0 && mix <= 1, "mix must be in [0, 1], got " + mix);
			require(shape != null, "shape must be set");
			require(trimBrightness >= 0 && trimBrightness <= 1, "trim_brightness must be in [0, 1], got " + trimBrightness);
			require(direction != null, "direction must be set");
		}

		/** Traveling down. */
		public Slime(int periodTicks, float bandPx, float mix, Shape shape, float trimBrightness) {
			this(periodTicks, bandPx, mix, shape, trimBrightness, DEFAULT_DIRECTION);
		}

		/** Triangle wave, no trim brightness blend. */
		public Slime(int periodTicks, float bandPx, float mix) {
			this(periodTicks, bandPx, mix, DEFAULT_SHAPE, DEFAULT_TRIM_BRIGHTNESS);
		}

		/** The defaults: period 60 ticks, band 24 px, mix 0.3, tri, trim brightness 0. */
		public Slime() {
			this(DEFAULT_PERIOD_TICKS, DEFAULT_BAND_PX, DEFAULT_MIX);
		}

		@Override
		public boolean supportsSpecial() {
			return true;
		}

		@Override
		public Kind kind() {
			return Kind.SLIME;
		}
	}

	/** The effect types, with their ids. */
	enum Kind {
		PULSING("pulsing", Pulsing.CODEC),
		TWINKLING("twinkling", Twinkling.CODEC),
		MAGMATIC("magmatic", Magmatic.CODEC),
		ANIMATED_TEXTURE("animated_texture", AnimatedTexture.CODEC),
		END_PORTAL("end_portal", EndPortal.CODEC),
		ECHOING("echoing", Echoing.CODEC),
		SLIME("slime", Slime.CODEC);

		private final Identifier id;
		private final MapCodec<? extends StyleEffect> codec;

		Kind(String path, MapCodec<? extends StyleEffect> codec) {
			this.id = TrimsGalore.id(path);
			this.codec = codec;
		}

		public Identifier id() {
			return id;
		}

		MapCodec<? extends StyleEffect> codec() {
			return codec;
		}

		static DataResult<Kind> byId(Identifier id) {
			return Arrays.stream(values()).filter(k -> k.id.equals(id)).findFirst()
				.map(DataResult::success)
				.orElseGet(() -> DataResult.error(() -> "Unknown style effect type " + id));
		}
	}

	/** Dispatches on {@code "type"} (e.g. {@code "trimsgalore:pulsing"}). */
	Codec<StyleEffect> CODEC = Identifier.CODEC.comapFlatMap(Kind::byId, Kind::id)
		.<StyleEffect>dispatch("type", StyleEffect::kind, Kind::codec);

	private static void require(boolean ok, String message) {
		if (!ok) {
			throw new IllegalArgumentException(message);
		}
	}
}
