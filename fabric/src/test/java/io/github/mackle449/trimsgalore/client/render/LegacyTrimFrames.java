package io.github.mackle449.trimsgalore.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.client.render.design.DesignTextureCache;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoBlooms;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingAnimation;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingShading;
import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
import io.github.mackle449.trimsgalore.client.render.lava.LavaShading;
import io.github.mackle449.trimsgalore.client.render.overlay.OverlayMask;
import io.github.mackle449.trimsgalore.client.render.slime.SlimeShading;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.resources.metadata.texture.PaletteMetadataSection;
import net.minecraft.client.resources.palette.Palette;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The texture builders as they were before the 2026-11 perf pass, frozen here as the reference "old path": every build
 * decodes its PNGs again and nothing is memoized. {@link TrimFrameIdentityTest} compares the cache's pixels with these.
 * Copies, deliberately: do not point them at the production code that replaced them.
 */
final class LegacyTrimFrames {
	/** One built texture: row-major ARGB. */
	record Pixels(int width, int height, int[] argb) {
	}

	private final ResourceManager resources;

	LegacyTrimFrames(ResourceManager resources) {
		this.resources = resources;
	}

	private static Identifier file(Identifier baseTexture) {
		return baseTexture.withPath(p -> "textures/" + p + ".png");
	}

	private static Pixels read(NativeImage image) {
		int[] argb = new int[image.getWidth() * image.getHeight()];
		for (int i = 0; i < argb.length; i++) {
			argb[i] = image.getPixel(i % image.getWidth(), i / image.getWidth());
		}
		return new Pixels(image.getWidth(), image.getHeight(), argb);
	}

	private static Optional<NativeImage> generatedBase(Identifier baseTexture) {
		return DesignTextureCache.shared().pixels(baseTexture).map(pixels -> {
			NativeImage image = new NativeImage(Cells.WIDTH, Cells.HEIGHT, false);
			for (int i = 0; i < pixels.length; i++) {
				image.setPixel(i % Cells.WIDTH, i / Cells.WIDTH, pixels[i]);
			}
			return image;
		});
	}

	private NativeImage openBase(Identifier baseTexture) throws IOException {
		Optional<NativeImage> generated = generatedBase(baseTexture);
		if (generated.isPresent()) {
			return generated.get();
		}
		try (InputStream in = resources.getResourceOrThrow(file(baseTexture)).open()) {
			return NativeImage.read(in);
		}
	}

	/** The base's size and per-pixel alpha. */
	Pixels alpha(Identifier baseTexture) throws IOException {
		try (NativeImage image = openBase(baseTexture)) {
			Pixels p = read(image);
			for (int i = 0; i < p.argb().length; i++) {
				p.argb()[i] >>>= 24;
			}
			return p;
		}
	}

	/** The old {@code paletted()}: a trim (or dust icon) recolored with a palette. */
	Pixels paletted(Identifier baseTexture, TrimPalette palette, boolean dustIcon) throws IOException {
		Optional<NativeImage> generated = generatedBase(baseTexture);
		if (generated.isPresent()) {
			try (NativeImage base = generated.get()) {
				Palette basePalette = Palette.load(resources.getResourceOrThrow(Palette.ID_CONVERTER.idToFile(ArmorTrimTextures.BASE_PALETTE)));
				try (NativeImage out = base.mappedCopy(TrimPixelMapper.mapping(basePalette, palette))) {
					return read(out);
				}
			}
		}
		Resource resource = resources.getResourceOrThrow(file(baseTexture));
		try (InputStream in = resource.open(); NativeImage base = NativeImage.read(in)) {
			if (dustIcon) {
				return new Pixels(base.getWidth(), base.getHeight(), DustIconMapper.remap(base.getPixels(), palette));
			}
			Identifier basePaletteId = resource.metadata().getSection(PaletteMetadataSection.TYPE)
				.map(PaletteMetadataSection::basePalette)
				.orElse(ArmorTrimTextures.BASE_PALETTE);
			Palette basePalette = Palette.load(resources.getResourceOrThrow(Palette.ID_CONVERTER.idToFile(basePaletteId)));
			try (NativeImage out = base.mappedCopy(TrimPixelMapper.mapping(basePalette, palette))) {
				return read(out);
			}
		}
	}

	/** The old {@code overlayPixels}: one twinkling frame. */
	Pixels overlay(Identifier baseTexture, OverlayMask mask, long frame) throws IOException {
		Pixels base = alpha(baseTexture);
		int[] alpha = new int[base.argb().length];
		mask.fill(frame, base.width(), base.height(), base.argb(), alpha);
		int[] rgb = new int[alpha.length];
		java.util.Arrays.fill(rgb, 0xFFFFFF);
		if (mask.needsShadeIndices()) {
			int[] marks = new int[TrimPalette.SIZE];
			boolean dust = Identifier.withDefaultNamespace("item/redstone").equals(baseTexture);
			for (int i = 0; i < marks.length; i++) {
				marks[i] = 0xFF000000 | 0xFF0000 | i;
			}
			Pixels marked = paletted(baseTexture, TrimPalette.of(marks), dust);
			int[] shades = new int[alpha.length];
			for (int i = 0; i < shades.length; i++) {
				int argb = marked.argb()[i];
				shades[i] = (argb & 0xFFFF00) == 0xFF0000 ? argb & 0xFF : 0;
			}
			mask.fillColors(frame, base.width(), base.height(), shades, rgb);
		} else if (mask.colored()) {
			mask.fillColors(frame, base.width(), base.height(), rgb);
		}
		int[] out = new int[alpha.length];
		for (int i = 0; i < out.length; i++) {
			int a = base.argb()[i] == 0 ? 0 : Math.clamp(alpha[i], 0, 255);
			out[i] = (a << 24) | (rgb[i] & 0xFFFFFF);
		}
		return new Pixels(base.width(), base.height(), out);
	}

	/** The old {@code lavaFrame} with the old per-pixel {@code LavaShading.recolor}. */
	Pixels lava(Identifier baseTexture, TrimPalette palette, LavaShading.Range range, LavaAnimation animation, int frame)
		throws IOException {
		Pixels base = alpha(baseTexture);
		int[] out = new int[base.argb().length];
		for (int y = 0; y < base.height(); y++) {
			for (int x = 0; x < base.width(); x++) {
				int i = y * base.width() + x;
				int a = base.argb()[i];
				out[i] = a == 0 ? 0 : (a << 24) | (LavaShading.shade(palette, animation.value(frame, x, y), range) & 0xFFFFFF);
			}
		}
		return new Pixels(base.width(), base.height(), out);
	}

	/** The old {@code echoFrame}. */
	Pixels echo(Identifier baseTexture, TrimPalette palette, EchoingAnimation animation, int frame, boolean glow) throws IOException {
		Pixels base = alpha(baseTexture);
		EchoingShading.Shades shades = new EchoingShading.Shades(palette);
		int[] out = glow
			? EchoingShading.paintOverlay(base.argb(), base.width(), base.height(), shades, animation, frame, null)
			: EchoingShading.paintBase(base.argb(), base.width(), base.height(), shades, animation, frame);
		return new Pixels(base.width(), base.height(), out);
	}

	/** The old {@code echoPassiveFrame}. */
	Pixels echoPassive(Identifier baseTexture, TrimPalette palette, EchoingAnimation animation, int frame, int group, long tick,
		EchoBlooms.Timing timing) throws IOException {
		Pixels base = alpha(baseTexture);
		int w = base.width();
		int h = base.height();
		List<EchoBlooms.Bloom> passive = EchoBlooms.passive(group, tick, timing);
		return new Pixels(w, h, EchoingShading.paintOverlay(base.argb(), w, h, new EchoingShading.Shades(palette), animation, frame,
			(x, y) -> EchoBlooms.field(passive, x, y, w, h, tick, timing), timing.bloomShade()));
	}

	/** The old {@code slimeFrame} with the old per-pixel {@code SlimeShading.paint}. */
	Pixels slime(Identifier baseTexture, TrimPalette palette, StyleEffect.Slime effect, int step, boolean dustIcon) throws IOException {
		Identifier basePaletteId = ArmorTrimTextures.BASE_PALETTE;
		NativeImage base;
		Optional<NativeImage> generated = generatedBase(baseTexture);
		if (generated.isPresent()) {
			base = generated.get();
		} else {
			Resource resource = resources.getResourceOrThrow(file(baseTexture));
			try (InputStream in = resource.open()) {
				base = NativeImage.read(in);
			}
			basePaletteId = resource.metadata().getSection(PaletteMetadataSection.TYPE)
				.map(PaletteMetadataSection::basePalette).orElse(basePaletteId);
		}
		try (base) {
			int[] argb = base.getPixels();
			int[] shades;
			if (dustIcon) {
				shades = SlimeShading.dustShades(argb);
			} else {
				Palette basePalette = Palette.load(resources.getResourceOrThrow(Palette.ID_CONVERTER.idToFile(basePaletteId)));
				int[] colors = new int[basePalette.size()];
				for (int i = 0; i < colors.length; i++) {
					colors[i] = basePalette.get(i);
				}
				shades = SlimeShading.trimShades(argb, colors);
			}
			int width = base.getWidth();
			double timePhase = step / (double) Math.max(1, effect.periodTicks());
			int[] out = new int[argb.length];
			for (int i = 0; i < out.length; i++) {
				int a = argb[i] >>> 24;
				if (a == 0 || shades[i] < 0) {
					out[i] = argb[i];
					continue;
				}
				double bodyY = BodyMap.bodyY(i % width, i / width, width);
				int c = SlimeShading.color(palette, shades[i], bodyY, effect, timePhase);
				out[i] = a << 24 | (c & 0xFFFFFF);
			}
			return new Pixels(width, base.getHeight(), out);
		}
	}

	/** The old Pulsing palette of one moment: the math {@code StyleRenderer} ran on every draw. */
	static TrimPalette pulsePalette(StyleEffect.Pulsing effect, TrimPalette palette, double time, RainbowPulse rainbow) {
		if (effect.usesTimeline()) {
			double t = Math.round(time / StyleRenderer.RAINBOW_PULSE_STEP) * StyleRenderer.RAINBOW_PULSE_STEP;
			return rainbow.timeline(palette, t, effect);
		}
		long whole = (long) Math.floor(time);
		return StyleRenderer.shiftPalette(palette, StyleRenderer.shift(effect, whole, (float) (time - whole)), effect.loop());
	}

	/** The old {@code SpecialPresets.specialPulsing}. */
	static StyleEffect.Pulsing specialPulsing(StyleEffect.Pulsing standard) {
		List<StyleEffect.Pulsing.Stop> stops = new ArrayList<>();
		List<StyleEffect.Pulsing.Point> curve = new ArrayList<>();
		for (int k = 0; k < TrimPalette.SIZE; k++) {
			stops.add(new StyleEffect.Pulsing.Stop((k + 0.5) / 8, k, 6, 0));
			curve.add(new StyleEffect.Pulsing.Point(k / 8.0, -1));
			curve.add(new StyleEffect.Pulsing.Point((k + 0.5) / 8, 0));
		}
		return new StyleEffect.Pulsing(320, standard.depth(), false, true, true, stops, curve, StyleEffect.Pulsing.Interp.SMOOTH);
	}
}
