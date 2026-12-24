package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.resources.palette.Palette;
import net.minecraft.client.resources.palette.PaletteMapping;

/**
 * Pure pixel mapping for trim textures (no GL, no NativeImage).
 *
 * <p>Colour convention: everything here is ARGB. That is what {@link TrimPalette}, {@link Palette},
 * {@link PaletteMapping} and {@code NativeImage.getPixel/getPixels/mappedCopy} all use at their public
 * surface (NativeImage converts from its internal ABGR itself), so no conversion happens in our code.
 * Vanilla semantics kept as-is: alpha-0 pixels and colours not in the base palette are left unchanged.
 */
public final class TrimPixelMapper {
	private TrimPixelMapper() {
	}

	public static Palette toPalette(TrimPalette palette) {
		return Palette.of(palette.colors().stream().mapToInt(Integer::intValue).toArray());
	}

	/** Vanilla mapping from the texture's base palette to the custom target palette. */
	public static PaletteMapping mapping(Palette basePalette, TrimPalette target) {
		return PaletteMapping.create(basePalette, toPalette(target));
	}

	/** Applies the mapping to ARGB pixels, returning a new array. */
	public static int[] mapPixels(int[] argbPixels, IntUnaryOperator mapping) {
		int[] out = new int[argbPixels.length];
		for (int i = 0; i < out.length; i++) {
			out[i] = mapping.applyAsInt(argbPixels[i]);
		}
		return out;
	}
}
