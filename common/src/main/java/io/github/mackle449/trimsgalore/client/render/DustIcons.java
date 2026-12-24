package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.client.render.overlay.OverlayMask;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TunedDust;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** The dust icon's palette/look logic, used by the item model wrapper and the texture cache. */
public final class DustIcons {
	/** The vanilla texture reskinned (resolved as {@code textures/item/redstone.png}); never copied into this repo. */
	public static final Identifier SOURCE_TEXTURE = Identifier.withDefaultNamespace("item/redstone");

	/**
	 * The icon palette for a dust stack (no armor overrides): its tuned colors, its blend, or for special dust (a style,
	 * no composition) the style's preset palette ({@link SpecialPresets}); a dust with none of these (plain dust in the
	 * creative tab, glow-only dust) or whose palette can't be read is grayscale ({@link #orGray}), never vanilla's red.
	 */
	public static Optional<TrimPalette> iconPalette(ItemStack stack) {
		return Optional.of(orGray(ownPalette(stack), () -> BlendPaletteResolver.palette(ArmorTrimTextures.BASE_PALETTE)));
	}

	private static Optional<TrimPalette> ownPalette(ItemStack stack) {
		TunedDust tuned = stack.get(TrimsGaloreComponents.TUNED.get());
		if (tuned != null && tuned.palette().isPresent()) {
			return tuned.palette();
		}
		DustComposition composition = stack.get(TrimsGaloreComponents.DUST.get());
		return composition != null
			? BlendPaletteResolver.resolve(composition, Optional.empty())
			: SpecialPresets.palette(new PaletteSource.None(), style(stack));
	}

	/**
	 * The dust's own palette, else the grayscale key ramp the trim textures are drawn in (vanilla's {@code trim_base}
	 * palette, read at runtime: {@code base}), else the built-in grays {@link ArmorTrimTextures#GRAY_PALETTE}. Pure.
	 */
	public static TrimPalette orGray(Optional<TrimPalette> own, java.util.function.Supplier<Optional<TrimPalette>> base) {
		return own.or(base).orElse(ArmorTrimTextures.GRAY_PALETTE);
	}

	/** A dust's style params: tuned dust's own (clamped to its style), else none (the style's defaults and special preset). */
	public static Optional<StyleParams> params(ItemStack stack) {
		TunedDust tuned = stack.get(TrimsGaloreComponents.TUNED.get());
		Optional<Holder<TrimStyle>> style = style(stack);
		if (tuned == null || style.isEmpty() || !style.get().isBound()) {
			return Optional.empty();
		}
		return StyleParams.sanitize(tuned.params(), style.get().value().params());
	}

	/** Palette None for special dust (no composition, not tuned), else its colors. */
	public static PaletteSource source(ItemStack stack, TrimPalette colors) {
		return TunedDust.isSpecial(stack) ? new PaletteSource.None() : new PaletteSource.Colors(colors);
	}

	public static Optional<Holder<TrimStyle>> style(ItemStack stack) {
		return Optional.ofNullable(stack.get(TrimsGaloreComponents.STYLE.get())).flatMap(TrimStyleComponent::style);
	}

	/** The dust's style look (the whole icon takes it); {@link StyleRenderer.Look#NONE} if unstyled. */
	public static StyleRenderer.Look iconLook(ItemStack stack) {
		TrimStyleComponent style = stack.get(TrimsGaloreComponents.STYLE.get());
		return style == null ? StyleRenderer.Look.NONE : StyleRenderer.look(style.style(), params(stack), style.glow());
	}

	/**
	 * The dust's style overlay (twinkling), drawn over the whole icon; empty if none. {@code colors} is the icon's palette
	 * ({@link #iconPalette}), which random and under sparkle colors are taken from.
	 */
	public static Optional<OverlayMask> iconOverlay(ItemStack stack, TrimPalette colors) {
		return StyleRenderer.overlay(source(stack, colors), style(stack), params(stack), Optional.of(colors));
	}

	private DustIcons() {
	}
}
