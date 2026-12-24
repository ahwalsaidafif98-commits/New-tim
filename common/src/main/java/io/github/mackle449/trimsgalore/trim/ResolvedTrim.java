package io.github.mackle449.trimsgalore.trim;

import java.util.Optional;
import net.minecraft.core.Holder;

/**
 * What render code sees: a pattern plus where its colors come from, regardless of which component held it.
 * {@code glow} draws the trim full-bright whatever its style. {@code params} are the trim's own advanced style
 * settings ({@code style_params}, already sanitized); absent = the style's defaults.
 */
public record ResolvedTrim(PatternSource pattern, PaletteSource palette, Optional<Holder<TrimStyle>> style, boolean glow,
		Optional<StyleParams> params) {
	/** A trim with glow off and default style settings. */
	public ResolvedTrim(PatternSource pattern, PaletteSource palette, Optional<Holder<TrimStyle>> style) {
		this(pattern, palette, style, false, Optional.empty());
	}

	/** A trim with default style settings. */
	public ResolvedTrim(PatternSource pattern, PaletteSource palette, Optional<Holder<TrimStyle>> style, boolean glow) {
		this(pattern, palette, style, glow, Optional.empty());
	}
}
