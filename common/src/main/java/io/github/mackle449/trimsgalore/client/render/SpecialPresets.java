package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedColors;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedRenderer;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;

/**
 * Special (stylish gem) trims are tuner presets (user, 2026-11-13; workbench {@code uncPreset}): a palette that reproduces
 * the style's own look plus that style's settings, drawn through the normal palette path. A trim is special when its
 * palette is {@link PaletteSource.None} and its style is {@code special}; the client resolves it here and never draws
 * a trim without a palette.
 * <ul>
 *   <li>Magmatic: {@link #texturePalette} of the lava frames, shades 0 to 7 ({@link #presetSettings}).</li>
 *   <li>Gateway (animated_texture): {@link #texturePalette} of the portal frames, the standard settings.</li>
 *   <li>Echoing: the sculk's own 8 colors ({@code EchoingAnimation.palette}).</li>
 *   <li>Voided: {@link #voidedPalette} of vanilla's layer colors, brightness 1 (user 2026-11-22: 2 was too bright),
 *   background {@code end_sky}.</li>
 *   <li>Slime: {@link #RAINBOW8}, saw wave, mix 0, trim brightness 1 ({@link #slime}).</li>
 *   <li>Twinkling: {@link #OPAL}, sparkle color random, else the standard settings.</li>
 *   <li>Pulsing: the user's preset ({@link #SPECIAL_PULSING}, {@link #specialPulsing}; user, 2026-11-24).</li>
 * </ul>
 * The constants and {@code texturePalette}, {@code voidedPalette}, {@code slime} are pure; {@link #preset} reads vanilla
 * textures through the client (render thread).
 */
public final class SpecialPresets {
	/** Eight rainbow shades: shade k is OKLab (0.7, 0.15 cos h, 0.15 sin h) with h = 0.5 + k/8 * 2 pi (8 distinct hues; workbench {@code RAINBOW8}). */
	public static final TrimPalette RAINBOW8 = rainbow8();
	/** Special Pulsing's palette (user's preset, workbench {@code SPECIAL_PULSE.pal}). */
	public static final TrimPalette SPECIAL_PULSING = TrimPalette.of(
		0xFFFF4F40, 0xFFF07E00, 0xFF96AA00, 0xFF00C436, 0xFF00BFE5, 0xFF2184FF, 0xFFA250FF, 0xFFFA50C1);
	/** Special Pulsing's loop (ticks). */
	public static final int SPECIAL_PULSING_TICKS = 320;
	/** Per-stop contrast of special Pulsing's stops. */
	public static final int SPECIAL_PULSING_CONTRAST = 6;
	/** Eight opal shades: shade k is OKLab (0.95 - 0.05k, 0.05 cos h, 0.05 sin h) with h = 0.5 + k/7 * 2 pi. */
	public static final TrimPalette OPAL = opal();
	/** The special Voided brightness. */
	public static final float VOIDED_BRIGHTNESS = 1f;
	/** Vanilla trim materials in the workbench's order ({@code M}); generated pulse ramps copy their shapes (lapis excepted). */
	public static final List<String> MATERIALS =
		List.of("quartz", "iron", "netherite", "redstone", "copper", "gold", "emerald", "diamond", "lapis", "amethyst", "resin", "coal");

	/** A {@link #MATERIALS} entry's palette id (coal is ours: {@code trimsgalore:trim/coal}). */
	public static Identifier materialPalette(String material) {
		return "coal".equals(material) ? io.github.mackle449.trimsgalore.TrimsGalore.id("trim/coal") : Identifier.withDefaultNamespace("trim/" + material);
	}

	/** Special Pulsing's stops and curve (every special Pulsing effect shares them). */
	private static final List<StyleEffect.Pulsing.Stop> SPECIAL_STOPS = specialStops();
	private static final List<StyleEffect.Pulsing.Point> SPECIAL_CURVE = specialCurve();

	private static RainbowPulse rainbowPulse;
	/** The Voided preset palette of the vanilla layer colors it was last made from. */
	private static float[] voidedFrom;
	private static TrimPalette voided;

	private SpecialPresets() {
	}

	/** A resolved special look: the preset palette and the effect to draw it with (the style's, with preset settings). */
	public record Preset(TrimPalette palette, StyleEffect effect) {
	}

	/** True if the trim is special: palette None on an {@code special} style whose effect has a preset. */
	public static boolean isSpecial(PaletteSource source, Optional<Holder<TrimStyle>> style) {
		return source instanceof PaletteSource.None && style.isPresent() && style.get().value().special()
			&& style.get().value().effect().supportsSpecial();
	}

	/** The preset of a special trim; empty if the trim is not special or the preset's textures can't be read. */
	public static Optional<Preset> preset(PaletteSource source, Optional<Holder<TrimStyle>> style) {
		return isSpecial(source, style) ? preset(style.get().value().effect()) : Optional.empty();
	}

	/** The preset palette of a special trim (see {@link #preset(PaletteSource, Optional)}). */
	public static Optional<TrimPalette> palette(PaletteSource source, Optional<Holder<TrimStyle>> style) {
		return isSpecial(source, style) ? presetPalette(style.get().value().effect()) : Optional.empty();
	}

	/** The effect to draw a trim with: the preset's for a special trim, else the style's own (empty if unstyled). */
	public static Optional<StyleEffect> effect(PaletteSource source, Optional<Holder<TrimStyle>> style) {
		Optional<StyleEffect> own = style.map(s -> s.value().effect());
		return isSpecial(source, style) ? own.map(SpecialPresets::presetSettings) : own;
	}

	/** The preset of an effect (client: reads vanilla textures and shaders); empty if it has none or they can't be read. */
	public static Optional<Preset> preset(StyleEffect effect) {
		return presetPalette(effect).map(p -> new Preset(p, settings(effect)));
	}

	/** The preset palette alone (asked for on every draw of a special trim). */
	private static Optional<TrimPalette> presetPalette(StyleEffect effect) {
		return switch (effect) {
			case StyleEffect.Pulsing pulsing -> Optional.of(SPECIAL_PULSING);
			case StyleEffect.Slime slime -> Optional.of(RAINBOW8);
			case StyleEffect.Animated animated -> LavaAnimations.get(animated.texture()).filter(LavaAnimation::hasColors)
				.map(LavaAnimation::texturePalette);
			case StyleEffect.Echoing echoing -> LavaAnimations.echoing(echoing.source()).map(a -> a.palette());
			case StyleEffect.EndPortal endPortal -> VoidedRenderer.vanillaColors().map(SpecialPresets::memoizedVoided);
			case StyleEffect.Twinkling twinkling -> Optional.of(OPAL);
		};
	}

	private static synchronized TrimPalette memoizedVoided(float[] vanilla) {
		if (vanilla != voidedFrom) {
			voided = voidedPalette(vanilla);
			voidedFrom = vanilla;
		}
		return voided;
	}

	/**
	 * The preset's settings for an effect (pure): Pulsing {@link #specialPulsing}, Slime {@link #slime}, Voided
	 * brightness 1 on the {@code end_sky} background, Twinkling {@link #twinkling}, others unchanged.
	 */
	public static StyleEffect settings(StyleEffect effect) {
		return switch (effect) {
			case StyleEffect.Pulsing pulsing -> specialPulsing(pulsing);
			case StyleEffect.Twinkling twinkling -> twinkling(twinkling);
			case StyleEffect.Slime slime -> slime(slime);
			case StyleEffect.EndPortal endPortal -> new StyleEffect.EndPortal(VOIDED_BRIGHTNESS, endPortal.nearestShade(), endPortal.farthestShade(),
				StyleEffect.EndPortal.Background.END_SKY);
			default -> effect;
		};
	}

	/**
	 * Everything a special trim's effect changes (pure): {@link #settings} plus special Magmatic's and Gateway's shades
	 * 0 to 7. {@link StyleSettings} applies the trim's own params on top of this.
	 */
	public static StyleEffect presetSettings(StyleEffect effect) {
		StyleEffect settings = settings(effect);
		return switch (settings) {
			case StyleEffect.Magmatic m -> new StyleEffect.Magmatic(m.source(), m.speed(), 0, 7);
			// Gateway's standard is the middle 6 shades (1..6); its special preset keeps the whole palette (0..7).
			case StyleEffect.AnimatedTexture a -> new StyleEffect.AnimatedTexture(a.source(), a.speed(), a.light(), 0, 7, a.smoothing());
			default -> settings;
		};
	}

	/**
	 * The special Pulsing settings (workbench {@code SPECIAL_PULSE.adv}): colors mode ("fade"), hold, loop
	 * {@link #SPECIAL_PULSING_TICKS}, smooth curve and color fade, curve points (k/8, -1) and ((k+0.5)/8, 0), one stop
	 * [(k+0.5)/8, k, contrast 6, brightness 0] per shade k = 0..7. The style's own depth stays.
	 */
	public static StyleEffect.Pulsing specialPulsing(StyleEffect.Pulsing standard) {
		return new StyleEffect.Pulsing(SPECIAL_PULSING_TICKS, standard.depth(), false, true, true, SPECIAL_STOPS, SPECIAL_CURVE,
			StyleEffect.Pulsing.Interp.SMOOTH);
	}

	private static List<StyleEffect.Pulsing.Stop> specialStops() {
		List<StyleEffect.Pulsing.Stop> stops = new ArrayList<>();
		for (int k = 0; k < TrimPalette.SIZE; k++) {
			stops.add(new StyleEffect.Pulsing.Stop((k + 0.5) / 8, k, SPECIAL_PULSING_CONTRAST, 0));
		}
		return List.copyOf(stops);
	}

	private static List<StyleEffect.Pulsing.Point> specialCurve() {
		List<StyleEffect.Pulsing.Point> curve = new ArrayList<>();
		for (int k = 0; k < TrimPalette.SIZE; k++) {
			curve.add(new StyleEffect.Pulsing.Point(k / 8.0, -1));
			curve.add(new StyleEffect.Pulsing.Point((k + 0.5) / 8, 0));
		}
		return List.copyOf(curve);
	}

	/** The special Slime settings: the style's period, band and direction, saw wave, mix 0, trim brightness 1. */
	public static StyleEffect.Slime slime(StyleEffect.Slime standard) {
		return new StyleEffect.Slime(standard.periodTicks(), standard.bandPx(), 0f, StyleEffect.Slime.Shape.SAW, 1f, standard.direction());
	}

	/** The special Twinkling settings: each sparkle a random shade of the palette, else the style's own. */
	public static StyleEffect.Twinkling twinkling(StyleEffect.Twinkling standard) {
		return new StyleEffect.Twinkling(standard.sparklesPerTick(), standard.sparkleTicks(), standard.peak(), standard.shape(),
			standard.size(), StyleEffect.Twinkling.Color.RANDOM, standard.colorShade(), standard.glow());
	}

	/**
	 * A texture's own colors as 8 shades by brightness (workbench {@code texPal}): every texel of every frame goes to
	 * band {@code k = clamp(round((1 - v) * 7), 0, 7)} ({@code v} its field value, the one the shading uses); a band's
	 * shade is the OKLab mean of its texels; an empty band copies the nearest filled band below it (lower index), else
	 * the one above; then back to sRGB. {@code frames} are opaque ARGB, {@code values} the same shape.
	 */
	public static TrimPalette texturePalette(int[][] frames, float[][] values) {
		double[][] sums = new double[TrimPalette.SIZE][4];
		for (int f = 0; f < frames.length; f++) {
			for (int i = 0; i < frames[f].length; i++) {
				int k = (int) Math.min(7, Math.max(0, Math.round((1 - values[f][i]) * 7.0)));
				double[] q = oklab(frames[f][i]);
				sums[k][0] += q[0];
				sums[k][1] += q[1];
				sums[k][2] += q[2];
				sums[k][3]++;
			}
		}
		double[][] bands = new double[TrimPalette.SIZE][];
		for (int k = 0; k < bands.length; k++) {
			double n = sums[k][3];
			bands[k] = n > 0 ? new double[] {sums[k][0] / n, sums[k][1] / n, sums[k][2] / n} : null;
		}
		int[] out = new int[TrimPalette.SIZE];
		for (int k = 0; k < out.length; k++) {
			double[] q = bands[k];
			if (q == null) {
				int below = k - 1;
				while (below >= 0 && bands[below] == null) {
					below--;
				}
				int above = k + 1;
				while (above < bands.length && bands[above] == null) {
					above++;
				}
				q = below >= 0 ? bands[below] : above < bands.length ? bands[above] : new double[] {0.5, 0, 0};
			}
			out[k] = fromOklab(q[0], q[1], q[2]);
		}
		return TrimPalette.of(out);
	}

	/**
	 * Voided's preset palette from vanilla's 16 layer colors (48 floats, linear): shade j takes the first layer i with
	 * {@code round(7 - i*7/15) == j}, each channel divided by that color's largest channel, then to sRGB.
	 */
	public static TrimPalette voidedPalette(float[] vanilla) {
		int[] out = new int[TrimPalette.SIZE];
		for (int j = 0; j < out.length; j++) {
			int i = 0;
			while (VoidedColors.shadeIndex(i) != j) {
				i++;
			}
			double r = vanilla[i * 3];
			double g = vanilla[i * 3 + 1];
			double b = vanilla[i * 3 + 2];
			double m = Math.max(r, Math.max(g, b));
			out[j] = 0xFF000000 | BlendPaletteResolver.linearToSrgb(r / m) << 16
				| BlendPaletteResolver.linearToSrgb(g / m) << 8 | BlendPaletteResolver.linearToSrgb(b / m);
		}
		return TrimPalette.of(out);
	}

	/**
	 * The shared pulse timeline, its ramps copied from the vanilla material palettes in the active resource packs (the
	 * game's own copies, {@link #MATERIALS}); built on first use, dropped on reload. Render thread only.
	 */
	public static synchronized RainbowPulse rainbowPulse() {
		if (rainbowPulse == null) {
			List<String> names = new ArrayList<>();
			List<TrimPalette> materials = new ArrayList<>();
			for (String material : MATERIALS) {
				Optional<TrimPalette> palette = BlendPaletteResolver.palette(materialPalette(material));
				if (palette.isPresent() && !RainbowPulse.EXCLUDED_TEMPLATE.equals(material)) {
					names.add(material);
					materials.add(palette.get());
				}
			}
			rainbowPulse = materials.isEmpty() ? new RainbowPulse(List.of("gray"), List.of(ArmorTrimTextures.GRAY_PALETTE))
				: new RainbowPulse(names, materials);
		}
		return rainbowPulse;
	}

	/** Called on resource reload (texture palettes live on their animations, which reload separately). */
	public static void reload() {
		synchronized (SpecialPresets.class) {
			rainbowPulse = null;
			voidedFrom = null;
			voided = null;
		}
		// Outside the lock: both memos have their own, and computing a pulse palette takes this one inside theirs.
		PulsePalettes.clear();
		StyleSettings.clearCache();
	}

	private static TrimPalette opal() {
		int[] out = new int[TrimPalette.SIZE];
		for (int k = 0; k < out.length; k++) {
			double h = 0.5 + k / 7.0 * 2 * Math.PI;
			out[k] = fromOklab(0.95 - 0.05 * k, 0.05 * Math.cos(h), 0.05 * Math.sin(h));
		}
		return TrimPalette.of(out);
	}

	private static TrimPalette rainbow8() {
		int[] out = new int[TrimPalette.SIZE];
		for (int k = 0; k < out.length; k++) {
			double h = 0.5 + k / 8.0 * 2 * Math.PI;
			out[k] = fromOklab(0.7, 0.15 * Math.cos(h), 0.15 * Math.sin(h));
		}
		return TrimPalette.of(out);
	}

	static double[] oklab(int argb) {
		return BlendPaletteResolver.linearToOklab(
			BlendPaletteResolver.srgbToLinear((argb >> 16) & 0xFF),
			BlendPaletteResolver.srgbToLinear((argb >> 8) & 0xFF),
			BlendPaletteResolver.srgbToLinear(argb & 0xFF));
	}

	/** OKLab to opaque sRGB, each linear channel clamped to [0, 1] (the workbench {@code okRgb}). */
	static int fromOklab(double lightness, double a, double b) {
		double[] rgb = BlendPaletteResolver.oklabToLinear(lightness, a, b);
		return 0xFF000000 | BlendPaletteResolver.linearToSrgb(rgb[0]) << 16
			| BlendPaletteResolver.linearToSrgb(rgb[1]) << 8 | BlendPaletteResolver.linearToSrgb(rgb[2]);
	}
}
