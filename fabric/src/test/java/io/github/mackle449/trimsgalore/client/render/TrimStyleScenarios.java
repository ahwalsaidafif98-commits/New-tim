package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache.Kind;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache.TextureKey;
import io.github.mackle449.trimsgalore.client.render.design.DesignTextureCache;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoBlooms;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingAnimation;
import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
import io.github.mackle449.trimsgalore.client.render.lava.LavaShading;
import io.github.mackle449.trimsgalore.client.render.overlay.OverlayMask;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingMask;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingParams;
import io.github.mackle449.trimsgalore.client.render.slime.SlimeShading;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;

/**
 * Every animated style (standard, variants, special preset) over a worn sheet, a leggings sheet, an item icon, the dust
 * icon and a drawn design: for a client time, the key the render code asks the cache for and the picture the old path
 * built for it.
 */
final class TrimStyleScenarios {
	/** One base texture; {@code dust}: the trimming-dust icon (shades ranked by luminance). */
	record Base(String name, Identifier id, boolean dust) {
		Kind kind() {
			return dust ? Kind.DUST_ICON : Kind.TRIM;
		}
	}

	interface Ask {
		TextureKey key(double time);
	}

	interface Reference {
		LegacyTrimFrames.Pixels pixels(double time) throws IOException;
	}

	/** One stream: {@code style} on {@code base}. */
	record Scenario(String style, Base base, Ask ask, Reference legacy) {
		String name() {
			return style + " on " + base.name();
		}
	}

	/** A custom palette with a half-transparent and a fully transparent shade: alpha must survive every path. */
	static final TrimPalette GLASS = TrimPalette.of(
		0xFFFFE0A0, 0x80FF9070, 0xFFF04848, 0x00D83030, 0xFF40C0C0, 0xC01480A0, 0xFF800C8C, 0xFF200828);

	final LavaAnimation flow;
	final LavaAnimation still;
	final LavaAnimation portal;
	final EchoingAnimation sculk;
	final RainbowPulse rainbow;
	final TrimPalette gold;

	TrimStyleScenarios() throws IOException {
		flow = VanillaResources.lava("block/lava_flow", 3);
		still = VanillaResources.lava("block/lava_still", 2);
		portal = VanillaResources.lava("block/nether_portal", 1);
		sculk = VanillaResources.sculk();
		rainbow = new RainbowPulse(SpecialPresets.MATERIALS, SpecialPresetsTest.vanillaMaterials());
		gold = VanillaResources.palette("trim/gold");
	}

	static List<Base> bases() {
		Cells cells = Cells.empty();
		for (int x = 0; x < Cells.WIDTH; x++) {
			for (int y = 0; y < Cells.HEIGHT; y++) {
				if ((x * 7 + y * 3) % 5 < 3) {
					cells = cells.with(x, y, (x + y) % 11 == 0 ? Cells.pinned((x + y) % 8) : Cells.DRAWN);
				}
			}
		}
		return List.of(
			new Base("sentry humanoid", Identifier.withDefaultNamespace("trims/entity/humanoid/sentry"), false),
			new Base("sentry leggings", Identifier.withDefaultNamespace("trims/entity/humanoid_leggings/sentry"), false),
			new Base("chestplate icon", Identifier.withDefaultNamespace("trims/items/chestplate_trim"), false),
			new Base("dust icon", Identifier.withDefaultNamespace("item/redstone"), true),
			new Base("design", DesignTextureCache.shared().base(cells, 1), false));
	}

	List<Scenario> all(LegacyTrimFrames legacy) {
		List<Scenario> out = new ArrayList<>();
		for (Base base : bases()) {
			add(out, base, legacy);
		}
		return out;
	}

	private void add(List<Scenario> out, Base base, LegacyTrimFrames legacy) {
		Identifier id = base.id();
		// Static trims, through the same cache.
		for (TrimPalette palette : new TrimPalette[] {gold, GLASS}) {
			out.add(new Scenario("static " + (palette == gold ? "gold" : "glass"), base,
				t -> new CustomTrimTextureCache.Key(id, palette, base.kind()),
				t -> legacy.paletted(id, palette, base.dust())));
		}
		pulsing(out, base, legacy, "pulsing", gold, new StyleEffect.Pulsing(40, 7f));
		pulsing(out, base, legacy, "pulsing loop linear", GLASS, new StyleEffect.Pulsing(33, 5f, true, false));
		pulsing(out, base, legacy, "pulsing curve and stops", gold, new StyleEffect.Pulsing(60, 6f, false, true, true,
			List.of(new StyleEffect.Pulsing.Stop(0.1, 0, 2, 0), new StyleEffect.Pulsing.Stop(0.55, 5, -3, 1)),
			List.of(new StyleEffect.Pulsing.Point(0.0, 0), new StyleEffect.Pulsing.Point(0.3, -0.8), new StyleEffect.Pulsing.Point(0.7, -0.2)),
			StyleEffect.Pulsing.Interp.LINEAR));
		pulsing(out, base, legacy, "pulsing special", SpecialPresets.SPECIAL_PULSING,
			SpecialPresets.specialPulsing(new StyleEffect.Pulsing(40, 7f)));

		lava(out, base, legacy, "magmatic", gold, flow, LavaShading.Range.MAGMATIC, 1f, true);
		lava(out, base, legacy, "magmatic still fast", GLASS, still, new LavaShading.Range(6f, 1f), 3.5f, true);
		lava(out, base, legacy, "magmatic special", flow.texturePalette(), flow, LavaShading.Range.FULL, 1f, true);
		lava(out, base, legacy, "gateway", gold, portal, new LavaShading.Range(1f, 6f), 1f, true);
		lava(out, base, legacy, "gateway unsmoothed", GLASS, portal, LavaShading.Range.FULL, 0.7f, false);
		lava(out, base, legacy, "gateway special", portal.texturePalette(), portal, LavaShading.Range.FULL, 1f, true);

		echo(out, base, legacy, "echoing", gold, 2);
		echo(out, base, legacy, "echoing fast glass", GLASS, 5.5);
		echo(out, base, legacy, "echoing special", sculk.palette(), 2);
		for (int group = 0; group < 4; group++) {
			passive(out, base, legacy, "echoing idle group " + group, group % 2 == 0 ? gold : sculk.palette(), 2 + group, group);
		}

		slime(out, base, legacy, "slime", gold, new StyleEffect.Slime(60, 24f, 0.3f, StyleEffect.Slime.Shape.TRI, 0f,
			StyleEffect.Slime.Direction.DOWN));
		slime(out, base, legacy, "slime sine up", GLASS, new StyleEffect.Slime(23, 9f, 0.6f, StyleEffect.Slime.Shape.SINE, 0.4f,
			StyleEffect.Slime.Direction.UP));
		slime(out, base, legacy, "slime special", SpecialPresets.RAINBOW8, SpecialPresets.slime(new StyleEffect.Slime()));

		TwinklingParams params = TwinklingParams.of(32, 8);
		twinkling(out, base, legacy, "twinkling", new TwinklingMask(params));
		twinkling(out, base, legacy, "twinkling special", new TwinklingMask(params, StyleRenderer.liftedPalette(SpecialPresets.OPAL)));
		twinkling(out, base, legacy, "twinkling under", TwinklingMask.under(params, StyleRenderer.liftedPalette(gold)));
	}

	private void pulsing(List<Scenario> out, Base base, LegacyTrimFrames legacy, String name, TrimPalette palette,
		StyleEffect.Pulsing effect) {
		// The new path exactly as StyleRenderer.paletteKey builds it (memoized palette math, one stream).
		out.add(new Scenario(name, base,
			t -> new CustomTrimTextureCache.PulseKey(base.id(), palette, effect, base.kind(),
				PulsePalettes.at(effect, palette, t, () -> rainbow)),
			t -> legacy.paletted(base.id(), LegacyTrimFrames.pulsePalette(effect, palette, t, rainbow), base.dust())));
	}

	private void lava(List<Scenario> out, Base base, LegacyTrimFrames legacy, String name, TrimPalette palette,
		LavaAnimation animation, LavaShading.Range range, float speed, boolean smoothing) {
		out.add(new Scenario(name, base,
			t -> new CustomTrimTextureCache.LavaKey(base.id(), palette, range, animation, animation.frameAt(t, speed, smoothing), speed,
				smoothing),
			t -> legacy.lava(base.id(), palette, range, animation, animation.frameAt(t, speed, smoothing))));
	}

	private void echo(List<Scenario> out, Base base, LegacyTrimFrames legacy, String name, TrimPalette palette, double speed) {
		for (boolean glow : new boolean[] {false, true}) {
			out.add(new Scenario(name + (glow ? " specks" : " base"), base,
				t -> new CustomTrimTextureCache.EchoKey(base.id(), palette, sculk, sculk.frameAt(t, speed), glow, speed),
				t -> legacy.echo(base.id(), palette, sculk, sculk.frameAt(t, speed), glow)));
		}
	}

	private void passive(List<Scenario> out, Base base, LegacyTrimFrames legacy, String name, TrimPalette palette, double speed,
		int group) {
		EchoBlooms.Timing timing = EchoBlooms.Timing.DEFAULT;
		out.add(new Scenario(name, base,
			t -> {
				long tick = (long) Math.floor(t);
				return new CustomTrimTextureCache.EchoPassiveKey(base.id(), palette, sculk, sculk.frameAt(tick, speed), group, tick, timing,
					speed);
			},
			t -> {
				long tick = (long) Math.floor(t);
				return legacy.echoPassive(base.id(), palette, sculk, sculk.frameAt(tick, speed), group, tick, timing);
			}));
	}

	private void slime(List<Scenario> out, Base base, LegacyTrimFrames legacy, String name, TrimPalette palette,
		StyleEffect.Slime effect) {
		out.add(new Scenario(name, base,
			t -> new CustomTrimTextureCache.SlimeKey(base.id(), palette, effect, SlimeShading.step(t, effect.periodTicks()), base.kind()),
			t -> legacy.slime(base.id(), palette, effect, SlimeShading.step(t, effect.periodTicks()), base.dust())));
	}

	private void twinkling(List<Scenario> out, Base base, LegacyTrimFrames legacy, String name, OverlayMask mask) {
		out.add(new Scenario(name, base,
			t -> new CustomTrimTextureCache.OverlayKey(base.id(), mask, mask.frameAt(t)),
			t -> legacy.overlay(base.id(), mask, mask.frameAt(t))));
	}
}
