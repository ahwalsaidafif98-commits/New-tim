package io.github.mackle449.trimsgalore.pricing;

import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;

/**
 * What a player designs in the tuner: 8 opaque shades, an optional style and the glow flag.
 * Alpha must be 255 (no invisible trims).
 */
public record DustDesign(List<Integer> shades, Optional<Holder<TrimStyle>> style, boolean glow) {
	public DustDesign {
		if (shades.size() != TrimPalette.SIZE) {
			throw new IllegalArgumentException("A design needs exactly " + TrimPalette.SIZE + " shades, got " + shades.size());
		}
		for (int argb : shades) {
			if (argb >>> 24 != 0xFF) {
				throw new IllegalArgumentException("Design shades must be opaque (alpha 255), got " + Integer.toHexString(argb));
			}
		}
		shades = List.copyOf(shades);
	}

	public DustDesign(TrimPalette palette, Optional<Holder<TrimStyle>> style, boolean glow) {
		this(palette.colors(), style, glow);
	}
}
