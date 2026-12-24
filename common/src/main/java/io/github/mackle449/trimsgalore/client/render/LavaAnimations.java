package io.github.mackle449.trimsgalore.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingAnimation;
import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.metadata.animation.AnimationFrame;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Loads vanilla animated textures ({@code block/lava_flow}, {@code lava_still}, {@code nether_portal}) from the active resource packs into
 * {@link LavaAnimation}s, at runtime (never copied into this repo; resource packs that replace the lava apply).
 * Luminance is Rec.709 of the RGB. Frames are cut from the strip (or grid) by the {@code .mcmeta} frame size
 * (square frames of the image width by default) and played in the {@code .mcmeta} {@code frames} order with each
 * entry's {@code time} or the default {@code frametime} (default 1), like vanilla; {@code interpolate} is ignored
 * because magmatic always cross-fades.
 *
 * <p>Echoing ({@link #echoing}) reads the same frames into an {@link EchoingAnimation} (color ranks, not luminance).
 *
 * <p>Loaded on first use, dropped on resource reload. A missing or malformed texture is logged once and the style
 * draws unstyled. Render thread only.
 */
public final class LavaAnimations {
	private static final Map<Identifier, Optional<LavaAnimation>> LOADED = new HashMap<>();
	private static final Map<Identifier, Optional<EchoingAnimation>> ECHOING = new HashMap<>();

	/** A texture's frames as read: per-frame luminance and opaque ARGB, play order and per-entry ticks. */
	private record Frames(int width, int height, float[][] luma, int[][] colors, int[] order, int[] durations) {
	}

	private LavaAnimations() {
	}

	/** The animation for an animated texture id (lava, nether portal), loading it on first use. */
	public static synchronized Optional<LavaAnimation> get(Identifier source) {
		Optional<LavaAnimation> known = LOADED.get(source);
		if (known == null) {
			known = read(Minecraft.getInstance().getResourceManager(), source)
				.map(f -> new LavaAnimation(f.width(), f.height(), f.luma(), f.colors(), f.order(), f.durations()));
			LOADED.put(source, known);
		}
		return known;
	}

	/** The Echoing animation (color ranks) for an animated texture id ({@code block/sculk}), loading it on first use. */
	public static synchronized Optional<EchoingAnimation> echoing(Identifier source) {
		Optional<EchoingAnimation> known = ECHOING.get(source);
		if (known == null) {
			known = read(Minecraft.getInstance().getResourceManager(), source)
				.map(f -> EchoingAnimation.of(f.width(), f.height(), f.colors(), f.order(), f.durations()));
			ECHOING.put(source, known);
		}
		return known;
	}

	/** Called on resource reload: forgets every loaded animation. */
	public static synchronized void reload() {
		LOADED.clear();
		ECHOING.clear();
	}

	private static Optional<Frames> read(ResourceManager resources, Identifier texture) {
		Identifier file = texture.withPath(p -> "textures/" + p + ".png");
		try {
			Resource resource = resources.getResourceOrThrow(file);
			Optional<AnimationMetadataSection> meta = resource.metadata().getSection(AnimationMetadataSection.TYPE);
			try (InputStream in = resource.open(); NativeImage image = NativeImage.read(in)) {
				FrameSize size = meta.map(m -> m.calculateFrameSize(image.getWidth(), image.getHeight()))
					.orElse(new FrameSize(image.getWidth(), image.getWidth()));
				int fw = size.width();
				int fh = size.height();
				int columns = image.getWidth() / fw;
				int count = columns * (image.getHeight() / fh);
				float[][] luma = new float[count][fw * fh];
				int[][] colors = new int[count][fw * fh];
				for (int f = 0; f < count; f++) {
					int ox = (f % columns) * fw;
					int oy = (f / columns) * fh;
					for (int y = 0; y < fh; y++) {
						for (int x = 0; x < fw; x++) {
							int argb = image.getPixel(ox + x, oy + y);
							colors[f][y * fw + x] = argb | 0xFF000000;
							luma[f][y * fw + x] = 0.2126f * ((argb >> 16) & 0xFF) + 0.7152f * ((argb >> 8) & 0xFF) + 0.0722f * (argb & 0xFF);
						}
					}
				}
				int defaultTime = Math.max(1, meta.map(AnimationMetadataSection::defaultFrameTime).orElse(1));
				List<AnimationFrame> listed = meta.flatMap(AnimationMetadataSection::frames).orElse(List.of());
				int n = listed.isEmpty() ? count : listed.size();
				int[] order = new int[n];
				int[] durations = new int[n];
				for (int i = 0; i < n; i++) {
					order[i] = listed.isEmpty() ? i : listed.get(i).index();
					durations[i] = Math.max(1, listed.isEmpty() ? defaultTime : listed.get(i).timeOr(defaultTime));
				}
				return Optional.of(new Frames(fw, fh, luma, colors, order, durations));
			}
		} catch (IOException | RuntimeException e) {
			TrimsGalore.LOGGER.error("Cannot load animated texture {} ({}); its trims draw unstyled", texture, file, e);
			return Optional.empty();
		}
	}
}
