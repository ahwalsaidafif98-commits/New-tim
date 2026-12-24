package io.github.mackle449.trimsgalore.client.render.slime;

import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.StyleSettings;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;

/**
 * Glue for the Slime style ({@link StyleEffect.Slime}): the cache key of the recolored trim texture now. Like magmatic
 * the trim texture itself is replaced (no overlay, no light change); armor, icons, held/dropped items and the dust icon
 * all take the same key on {@link StyleRenderer#clientTime}.
 */
public final class SlimeTrims {
	private SlimeTrims() {
	}

	/** The effective Slime effect of a trim (effect, special preset, params; {@link StyleSettings}), if it is one. */
	public static Optional<StyleEffect.Slime> slime(PaletteSource source, Optional<Holder<TrimStyle>> style, Optional<StyleParams> params) {
		return StyleSettings.effect(source, style, params).filter(StyleEffect.Slime.class::isInstance).map(StyleEffect.Slime.class::cast);
	}

	/** True if the style is Slime. */
	public static boolean isSlime(Optional<Holder<TrimStyle>> style) {
		return style.isPresent() && style.get().value().effect() instanceof StyleEffect.Slime;
	}

	/**
	 * The key of {@code base} (a trim texture, or the dust icon with {@code kind} DUST_ICON) now. {@code colors} is the
	 * palette read as colors (a special trim's preset palette); a special trim ({@code source} None on an
	 * special style) draws with the preset's Slime settings ({@code SpecialPresets.slime}, then its params).
	 */
	public static Optional<CustomTrimTextureCache.SlimeKey> key(Identifier base, PaletteSource source, Optional<Holder<TrimStyle>> style,
		Optional<StyleParams> params, Optional<TrimPalette> colors, CustomTrimTextureCache.Kind kind) {
		return slime(source, style, params).flatMap(effect -> colors.map(palette -> {
			int step = SlimeShading.step(StyleRenderer.clientTime(), effect.periodTicks());
			return new CustomTrimTextureCache.SlimeKey(base, palette, effect, step, kind);
		}));
	}
}
