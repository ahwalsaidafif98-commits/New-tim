package io.github.mackle449.trimsgalore.client.tuner;

import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParamSpec;
import io.github.mackle449.trimsgalore.trim.StyleParams.Value;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The Advanced page's controls per style, in the workbench's order and with its labels and slider ranges (v189:
 * {@code tuAdvCtl}, {@code twCtl}, {@code slCtl}, {@code mgCtl}, {@code gwCtl}, {@code vdCtl}, {@code ecCtl}), mapped to
 * the game's param names. Ranges are the workbench's normal (not "break limits") ranges inside the style's declared
 * ones; a param a pack adds gets a plain slider or cycle from its spec. Labels are lang keys
 * {@code screen.trimsgalore.tuner.ctl.<label>} (choices: {@code .<label>.<word>}).
 */
public final class TunerControls {
	private TunerControls() {
	}

	/** One control row. */
	public sealed interface Ctl {
		/** Row height in the list (GUI px). */
		default int height() {
			return 20;
		}

		/** The params this row edits. */
		List<String> params();
	}

	/** A vanilla slider "label: value"; {@code scale} = param per shown unit (idle pulse: seconds shown, ticks stored). */
	public record Slider(String param, String label, double min, double max, double step, double scale) implements Ctl {
		@Override
		public List<String> params() {
			return List.of(param);
		}
	}

	/** A vanilla cycle button "label: choice" (left click next, right click previous). */
	public record Cycle(String param, String label, List<Choice> choices) implements Ctl {
		@Override
		public List<String> params() {
			return List.of(param);
		}
	}

	public record Choice(Value value, String word) {
	}

	/** A label and 8 palette swatches picking one shade; shown only while {@code whenParam} is {@code whenWord}. */
	public record ShadeRow(String param, String label, String whenParam, String whenWord) implements Ctl {
		@Override
		public int height() {
			return 18;
		}

		@Override
		public List<String> params() {
			return List.of(param);
		}
	}

	/** The palette with two markers (ring = {@code a}, filled = {@code b}); click moves the nearer one. */
	public record ShadePair(String a, String b, String label) implements Ctl {
		@Override
		public int height() {
			return 14;
		}

		@Override
		public List<String> params() {
			return List.of(a, b);
		}
	}

	/** On/off switches in one row (Echoing's bloom triggers). */
	public record Toggles(String label, List<String> switches) implements Ctl {
		@Override
		public int height() {
			return 22;
		}

		@Override
		public List<String> params() {
			return switches;
		}
	}

	/** The one "shade range" row of every style that spans the palette between two shades (either order). */
	private static ShadePair shadeRange(String a, String b) {
		return new ShadePair(a, b, "shade_range");
	}

	private static Choice word(String w) {
		return new Choice(new Value.Text(w), w);
	}

	private static Choice num(int v, String word) {
		return new Choice(new Value.Num(v), word);
	}

	/** The rows for {@code effect}'s style; only params {@code specs} declares appear, unknown declared params last. */
	public static List<Ctl> of(StyleEffect effect, Map<String, StyleParamSpec> specs) {
		List<Ctl> rows = new ArrayList<>();
		switch (effect) {
			case StyleEffect.Pulsing p -> {
				rows.add(new Cycle("mode", "palette", List.of(word("slide"), word("fade"))));
				rows.add(new Cycle("past_darkest", "past_darkest", List.of(word("hold"), word("loop"))));
				rows.add(new Slider("period_ticks", "loop", 10, 1200, 1, 1));
				rows.add(new Cycle("smooth", "brightness_curve", List.of(num(1, "smooth"), num(0, "linear"))));
				rows.add(new Cycle("color_fade", "color_fade", List.of(word("smooth"), word("linear"), word("step"))));
			}
			case StyleEffect.Twinkling t -> {
				rows.add(new Slider("sparkles_per_tick", "rate", 1, 32, 0.01, 1));
				rows.add(new Slider("sparkle_ticks", "sparkle_ticks", 2, 40, 1, 1));
				rows.add(new Cycle("shape", "sparkle_shape", List.of(word("smooth"), word("blink"))));
				rows.add(new Cycle("size", "sparkle_size", List.of(word("pixel"), word("halo"), word("cross"), word("bloom"))));
				rows.add(new Cycle("color", "sparkle_color", List.of(word("lightest"), word("under"), word("palette"), word("random"), word("white"))));
				rows.add(new ShadeRow("color_shade", "color_shade", "color", "palette"));
				rows.add(new Slider("peak", "peak", 0.3, 1, 0.05, 1));
				rows.add(new Cycle("glow", "sparkles_glow", List.of(num(1, "on"), num(0, "off"))));
			}
			case StyleEffect.Slime s -> {
				rows.add(new Slider("period_ticks", "wave_period", 20, 400, 2, 1));
				rows.add(new Cycle("direction", "direction", List.of(word("down"), word("up"))));
				rows.add(new Slider("band_px", "band", 4, 64, 1, 1));
				rows.add(new Cycle("shape", "wave_shape", List.of(word("tri"), word("sine"), word("saw"))));
				rows.add(new Slider("mix", "mix", 0, 1, 0.05, 1));
				rows.add(new Slider("trim_brightness", "trim_brightness", 0, 1, 0.05, 1));
			}
			case StyleEffect.Magmatic m -> {
				rows.add(new Cycle("source", "lava", List.of(word("flow"), word("still"))));
				rows.add(new Slider("speed", "speed", 0.25, 4, 0.25, 1));
				rows.add(shadeRange("lightest_shade", "darkest_shade"));
			}
			case StyleEffect.AnimatedTexture a -> {
				rows.add(new Slider("speed", "speed", 0.25, 4, 0.25, 1));
				rows.add(shadeRange("lightest_shade", "darkest_shade"));
				rows.add(new Slider("light", "light_level", 0, 15, 1, 1));
				rows.add(new Cycle("smoothing", "smoothing", List.of(num(1, "on"), num(0, "off"))));
			}
			case StyleEffect.EndPortal v -> {
				rows.add(new Slider("brightness", "brightness", 0.5, 8, 0.05, 1));
				rows.add(new Slider("star_speed", "star_speed", 0.25, 8, 0.25, 1));
				rows.add(shadeRange("nearest_shade", "farthest_shade"));
				rows.add(new Slider("layer_min", "layer_min", 1, 15, 1, 1));
				rows.add(new Slider("layer_max", "layer_max", 1, 15, 1, 1));
				rows.add(new Slider("star_scale", "star_scale", 0.25, 8, 0.05, 1));
				rows.add(new Cycle("anchor", "anchor", List.of(word("screen"), word("armor"))));
				rows.add(new Cycle("background", "background", Arrays.stream(StyleEffect.EndPortal.Background.values())
					.map(b -> word(b.getSerializedName())).toList()));
			}
			case StyleEffect.Echoing e -> {
				rows.add(new Slider("breathing_speed", "breathing_speed", 0.25, 4, 0.25, 1));
				rows.add(new Slider("bloom_speed", "bloom_speed", 0.2, 2, 0.05, 1));
				rows.add(new Slider("bloom_life", "bloom_life", 30, 300, 10, 1));
				rows.add(new Cycle("bloom_color", "bloom_color", List.of(word("lightest"), word("palette"))));
				rows.add(new ShadeRow("bloom_shade", "bloom_shade", "bloom_color", "palette"));
				rows.add(new Slider("idle_pulse_ticks", "idle_pulse", 0, 20, 1, 20));
				rows.add(new Toggles("blooms_on", List.of("bloom_footsteps", "bloom_sounds", "bloom_attacks", "bloom_hurt")));
			}
		}
		// keep only declared params, clamp slider ranges into the spec, then add any declared param left over
		List<Ctl> out = new ArrayList<>();
		Set<String> used = new HashSet<>();
		for (Ctl ctl : rows) {
			if (!specs.keySet().containsAll(ctl.params())) {
				continue;
			}
			used.addAll(ctl.params());
			if (ctl instanceof Slider s) {
				StyleParamSpec spec = specs.get(s.param());
				double min = Math.max(s.min() * s.scale(), spec.min()) / s.scale();
				double max = Math.min(s.max() * s.scale(), spec.max()) / s.scale();
				out.add(new Slider(s.param(), s.label(), Math.min(min, max), Math.max(min, max), s.step(), s.scale()));
			} else {
				out.add(ctl);
			}
		}
		new TreeMap<>(specs).forEach((name, spec) -> {
			if (used.contains(name) || spec.type().pairs()) {
				return;
			}
			if (spec.type() == StyleParamSpec.Type.ENUM) {
				out.add(new Cycle(name, name, spec.values().stream().map(TunerControls::word).toList()));
			} else {
				double step = spec.type() == StyleParamSpec.Type.INT ? 1 : (spec.max() - spec.min()) / 100;
				out.add(new Slider(name, name, spec.min(), spec.max(), step, 1));
			}
		});
		return out;
	}

	/** The style's default for {@code param}: the spec's default (empty pairs for stops / curve). */
	public static Value defaultValue(StyleParamSpec spec) {
		return switch (spec.type()) {
			case ENUM -> new Value.Text(spec.defaultText());
			case STOPS, CURVE -> new Value.Pairs(List.of());
			default -> new Value.Num(spec.defaultNumber());
		};
	}
}
