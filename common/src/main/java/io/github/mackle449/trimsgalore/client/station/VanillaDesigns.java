package io.github.mackle449.trimsgalore.client.station;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.ArmorTrimTextures;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.PieceRegions;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import net.minecraft.client.resources.metadata.texture.PaletteMetadataSection;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.client.resources.palette.Palette;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.equipment.trim.TrimPattern;

/**
 * A registered trim pattern (vanilla or datapack) read back as a design: each opaque pixel of its humanoid and
 * leggings textures becomes the pinned shade whose palette key color it has (the texture's own
 * {@code palette.base_palette}, vanilla's {@code trim_base}), so the design draws like the pattern in any palette.
 * The textures are read from the client's resources at runtime, never copied.
 */
public final class VanillaDesigns {
	private VanillaDesigns() {
	}

	/**
	 * One design layer from a trim texture (row-major ARGB, {@code width x height} a whole multiple of 64x32; a larger
	 * texture takes the first opaque pixel of each cell's block) and the 8 key colors in shade order. A cell inside a
	 * piece region of {@code layer} with an opaque pixel is pinned to the nearest key's shade (an exact key is its own
	 * nearest); everything else is empty. Empty cells too if the size or the key count is wrong.
	 */
	public static Cells convert(int width, int height, int[] argb, int[] keys, int layer) {
		if (width < Cells.WIDTH || width % Cells.WIDTH != 0 || height != width / 2 || argb.length != width * height
			|| keys.length != 8) {
			return Cells.empty();
		}
		int scale = width / Cells.WIDTH;
		byte[] packed = new byte[Cells.PACKED_BYTES];
		for (PieceRegions.Region r : PieceRegions.all()) {
			if (r.layer() != layer) {
				continue;
			}
			for (int y = r.y(); y < r.y() + r.h(); y++) {
				for (int x = r.x(); x < r.x() + r.w(); x++) {
					int pixel = sample(argb, width, scale, x, y);
					if ((pixel >>> 24) != 0) {
						int i = y * Cells.WIDTH + x;
						int value = Cells.pinned(nearest(pixel, keys));
						packed[i >> 1] |= (byte) ((i & 1) == 0 ? value : value << 4);
					}
				}
			}
		}
		return Cells.ofPacked(packed);
	}

	private static int sample(int[] argb, int width, int scale, int x, int y) {
		for (int dy = 0; dy < scale; dy++) {
			for (int dx = 0; dx < scale; dx++) {
				int pixel = argb[(y * scale + dy) * width + x * scale + dx];
				if ((pixel >>> 24) != 0) {
					return pixel;
				}
			}
		}
		return 0;
	}

	private static int nearest(int pixel, int[] keys) {
		int best = 0;
		int bestDistance = Integer.MAX_VALUE;
		for (int i = 0; i < keys.length; i++) {
			int dr = ((pixel >> 16) & 0xFF) - ((keys[i] >> 16) & 0xFF);
			int dg = ((pixel >> 8) & 0xFF) - ((keys[i] >> 8) & 0xFF);
			int db = (pixel & 0xFF) - (keys[i] & 0xFF);
			int distance = dr * dr + dg * dg + db * db;
			if (distance < bestDistance) {
				best = i;
				bestDistance = distance;
			}
		}
		return best;
	}

	/** The design of {@code pattern}, named after it; empty if its textures give nothing to draw. */
	public static Optional<TrimDesign> load(ResourceManager resources, TrimPattern pattern) {
		Cells layer1 = layer(resources, pattern.assetId(), EquipmentClientInfo.LayerType.HUMANOID, 1);
		Cells layer2 = layer(resources, pattern.assetId(), EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS, 2);
		return new TrimDesign(TrimDesign.cleanName(pattern.description().getString()), layer1, layer2).validate().result();
	}

	private static Cells layer(ResourceManager resources, Identifier assetId, EquipmentClientInfo.LayerType type, int layer) {
		Identifier file = ArmorTrimTextures.baseTexture(assetId, type.trimAssetPrefix()).withPath(p -> "textures/" + p + ".png");
		try {
			Resource resource = resources.getResourceOrThrow(file);
			Identifier keyId = resource.metadata().getSection(PaletteMetadataSection.TYPE)
				.map(PaletteMetadataSection::basePalette)
				.orElse(ArmorTrimTextures.BASE_PALETTE);
			Palette palette = Palette.load(resources.getResourceOrThrow(Palette.ID_CONVERTER.idToFile(keyId)));
			int[] keys = new int[palette.size()];
			for (int i = 0; i < keys.length; i++) {
				keys[i] = palette.get(i);
			}
			try (InputStream in = resource.open(); NativeImage image = NativeImage.read(in)) {
				int w = image.getWidth();
				int h = image.getHeight();
				int[] argb = new int[w * h];
				for (int y = 0; y < h; y++) {
					for (int x = 0; x < w; x++) {
						argb[y * w + x] = image.getPixel(x, y);
					}
				}
				return convert(w, h, argb, keys, layer);
			}
		} catch (IOException | RuntimeException e) {
			TrimsGalore.LOGGER.warn("Cannot read trim texture {} into the trimming station", file, e);
			return Cells.empty();
		}
	}

	/** The template item of a pattern by vanilla's naming ({@code <pattern>_armor_trim_smithing_template}), if any. */
	public static Identifier templateItemId(Identifier patternId) {
		return patternId.withPath(p -> p + "_armor_trim_smithing_template");
	}
}
