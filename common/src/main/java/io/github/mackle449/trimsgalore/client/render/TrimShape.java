package io.github.mackle449.trimsgalore.client.render;

import java.util.BitSet;

/**
 * What item quads depend on in a texture's pixels: which texels are fully transparent (no quad) and whether any is
 * partly so (translucent render type). Frames of one animated trim usually share it, so their quads are baked once.
 * The bit set is never changed after {@link #of}.
 */
public record TrimShape(int width, int height, BitSet transparent, boolean translucent) {
	/** The shape of row-major ARGB pixels. */
	public static TrimShape of(int width, int height, int[] argb) {
		BitSet transparent = new BitSet(argb.length);
		boolean translucent = false;
		for (int i = 0; i < argb.length; i++) {
			int alpha = argb[i] >>> 24;
			if (alpha == 0) {
				transparent.set(i);
			} else if (alpha != 255) {
				translucent = true;
			}
		}
		return new TrimShape(width, height, transparent, translucent);
	}
}
