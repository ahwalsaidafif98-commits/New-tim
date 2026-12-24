package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.client.render.echoing.EchoingAnimation;
import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;

/** The client jar's (and the mod's) {@code assets/} on the test classpath as a {@link ResourceManager}, counting opens. */
final class VanillaResources implements ResourceManager {
	/** Streams opened per file, so a test can tell how often a texture was decoded. */
	final Map<Identifier, Integer> opens = new HashMap<>();

	@Override
	public Optional<Resource> getResource(Identifier file) {
		String path = "/assets/" + file.getNamespace() + "/" + file.getPath();
		if (VanillaResources.class.getResource(path) == null) {
			return Optional.empty();
		}
		IoSupplier<InputStream> data = () -> {
			opens.merge(file, 1, Integer::sum);
			return VanillaResources.class.getResourceAsStream(path);
		};
		IoSupplier<ResourceMetadata> metadata = () -> {
			try (InputStream in = VanillaResources.class.getResourceAsStream(path + ".mcmeta")) {
				return in == null ? ResourceMetadata.EMPTY : ResourceMetadata.fromJsonStream(in);
			}
		};
		return Optional.of(new Resource(null, data, metadata));
	}

	@Override
	public Set<String> getNamespaces() {
		throw new UnsupportedOperationException();
	}

	@Override
	public List<Resource> getResourceStack(Identifier id) {
		throw new UnsupportedOperationException();
	}

	@Override
	public Map<Identifier, Resource> listResources(String path, Selector selector) {
		throw new UnsupportedOperationException();
	}

	@Override
	public Map<Identifier, List<Resource>> listResourceStacks(String path, Selector selector) {
		throw new UnsupportedOperationException();
	}

	@Override
	public Stream<PackResources> listPacks() {
		throw new UnsupportedOperationException();
	}

	/** A resource palette's 8 colors (opaque). */
	static io.github.mackle449.trimsgalore.trim.TrimPalette palette(String name) throws IOException {
		var image = image("/assets/minecraft/textures/palettes/" + name + ".png");
		int[] colors = new int[8];
		for (int i = 0; i < 8; i++) {
			colors[i] = image.getRGB(i, 0) | 0xFF000000;
		}
		return io.github.mackle449.trimsgalore.trim.TrimPalette.of(colors);
	}

	private static java.awt.image.BufferedImage image(String path) throws IOException {
		try (InputStream in = VanillaResources.class.getResourceAsStream(path)) {
			if (in == null) {
				throw new IOException(path + " not on the test classpath");
			}
			return ImageIO.read(in);
		}
	}

	/** Square frames of a vanilla animated texture, in strip order, each shown {@code frametime} ticks. */
	private record Strip(int size, float[][] luma, int[][] colors, int[] order, int[] durations) {
	}

	private static Strip strip(String texture, int frametime) throws IOException {
		var image = image("/assets/minecraft/textures/" + texture + ".png");
		int w = image.getWidth();
		int count = image.getHeight() / w;
		float[][] luma = new float[count][w * w];
		int[][] colors = new int[count][w * w];
		for (int f = 0; f < count; f++) {
			for (int y = 0; y < w; y++) {
				for (int x = 0; x < w; x++) {
					int argb = image.getRGB(x, f * w + y);
					colors[f][y * w + x] = argb | 0xFF000000;
					luma[f][y * w + x] = 0.2126f * ((argb >> 16) & 0xFF) + 0.7152f * ((argb >> 8) & 0xFF) + 0.0722f * (argb & 0xFF);
				}
			}
		}
		int[] order = new int[count];
		int[] durations = new int[count];
		for (int i = 0; i < count; i++) {
			order[i] = i;
			durations[i] = frametime;
		}
		return new Strip(w, luma, colors, order, durations);
	}

	static LavaAnimation lava(String texture, int frametime) throws IOException {
		Strip s = strip(texture, frametime);
		return new LavaAnimation(s.size(), s.size(), s.luma(), s.colors(), s.order(), s.durations());
	}

	static EchoingAnimation sculk() throws IOException {
		Strip s = strip("block/sculk", 40);
		return EchoingAnimation.of(s.size(), s.size(), s.colors(), s.order(), s.durations());
	}
}
