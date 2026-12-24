package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.client.render.design.DesignShader;
import io.github.mackle449.trimsgalore.client.render.design.DesignTextureCache;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.ResolvedTrim;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.resources.Identifier;

/** Texture-id and palette-source logic for worn-armor trims, kept free of mixin code so it is unit-testable. */
public final class ArmorTrimTextures {
	/** Vanilla's base palette; used when a custom palette's texture cannot be built. */
	public static final Identifier BASE_PALETTE = Identifier.withDefaultNamespace("trim_base");

	private ArmorTrimTextures() {
	}

	/**
	 * Vanilla's base texture id ({@code TrimTextureKey.getOrPrepareTexture}):
	 * {@code patternAssetId.withPath(p -> layerType.trimAssetPrefix() + "/" + p)}.
	 */
	public static Identifier baseTexture(Identifier patternAssetId, String trimAssetPrefix) {
		return patternAssetId.withPath(p -> trimAssetPrefix + "/" + p);
	}

	/** The 8 trim_base grays as a palette: what a design draws with if its real palette can't be read. */
	public static final TrimPalette GRAY_PALETTE =
		TrimPalette.of(java.util.stream.IntStream.range(0, TrimPalette.SIZE).map(DesignShader::argb).toArray());

	/**
	 * The one base-texture lookup for a worn trim, whatever its pattern source: a vanilla pattern's resource texture,
	 * or a design's generated base for this layer (leggings sheet = layer 2, every other layer type = layer 1).
	 */
	public static Identifier baseTexture(ResolvedTrim trim, EquipmentClientInfo.LayerType layerType) {
		return switch (trim.pattern()) {
			case PatternSource.Vanilla vanilla -> baseTexture(vanilla.pattern().value().assetId(), layerType.trimAssetPrefix());
			case PatternSource.Design design -> DesignTextureCache.shared()
				.base(design.design(), layerType == EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS ? 2 : 1);
		};
	}

	/**
	 * Picks the handle for a palette source: {@code Ref} goes through {@code refLookup} (vanilla's paletted
	 * manager), {@code Colors} through {@code colorsLookup}, {@code Blend} through {@code blendResolver} (for the
	 * equipment asset being rendered) and then {@code colorsLookup}, {@code None} takes {@code nonePalette} (a special
	 * trim's preset palette, {@link SpecialPresets}) through {@code colorsLookup}; an empty result uses
	 * {@code fallback} (trim_base).
	 */
	public static PalettedTextureManager.Handle select(
		PaletteSource source,
		Function<Identifier, PalettedTextureManager.Handle> refLookup,
		Function<TrimPalette, Optional<? extends PalettedTextureManager.Handle>> colorsLookup,
		Function<DustComposition, Optional<TrimPalette>> blendResolver,
		Optional<TrimPalette> nonePalette,
		Supplier<PalettedTextureManager.Handle> fallback
	) {
		return switch (source) {
			case PaletteSource.Ref ref -> refLookup.apply(ref.paletteId());
			case PaletteSource.Colors colors -> colorsLookup.apply(colors.palette())
				.<PalettedTextureManager.Handle>map(h -> h)
				.orElseGet(fallback);
			case PaletteSource.None none -> nonePalette.flatMap(colorsLookup)
				.<PalettedTextureManager.Handle>map(h -> h)
				.orElseGet(fallback);
			case PaletteSource.Blend blend -> blendResolver.apply(blend.composition())
				.flatMap(colorsLookup)
				.<PalettedTextureManager.Handle>map(h -> h)
				.orElseGet(fallback);
		};
	}
}
