package io.github.mackle449.trimsgalore.client.model;

import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.DustIcons;
import io.github.mackle449.trimsgalore.client.render.ItemTrimLayers;
import io.github.mackle449.trimsgalore.client.render.LavaTrims;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.TrimOverlays;
import io.github.mackle449.trimsgalore.client.render.SpecialPresets;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingTrims;
import io.github.mackle449.trimsgalore.client.render.slime.SlimeTrims;
import io.github.mackle449.trimsgalore.client.render.overlay.OverlayMask;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import net.minecraft.core.Holder;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedRenderer;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TunedDust;
import java.util.Optional;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;

/**
 * Wraps the {@code trimming_dust} item model: a dust with a resolvable composition draws vanilla's redstone
 * texture (read from resources at runtime) recolored with its blended palette (tuned dust: its own palette; special
 * dust: its style's preset palette; plain dust: the grayscale trim key ramp, never vanilla's red). Every
 * style layer reads the dust's own params ({@link DustIcons#params}: tuned dust, incl. a modified special dust), so e.g. a
 * Voided dust anchored to the armor draws its stars fixed to the icon (the item path writes the icon's UVs).
 */
public final class TrimmingDustItemModel extends DelegatingItemModel {
	private final ModelRenderProperties baseProperties;
	private final Matrix4fc baseTransform;

	public TrimmingDustItemModel(ItemModel wrapped, ModelRenderProperties baseProperties, Matrix4fc baseTransform) {
		super(wrapped);
		this.baseProperties = baseProperties;
		this.baseTransform = baseTransform;
	}

	@Override
	public void update(ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver,
		ItemDisplayContext displayContext, ClientLevel level, ItemOwner owner, int seed) {
		Optional<TrimPalette> palette = DustIcons.iconPalette(stack);
		if (palette.isEmpty()) {
			wrapped.update(state, stack, resolver, displayContext, level, owner, seed);
			return;
		}
		TrimPalette colors = palette.get();
		Optional<Holder<TrimStyle>> style = DustIcons.style(stack);
		// Special dust has no composition: palette None (its colors above are the preset's), so the style's preset
		// settings apply below.
		PaletteSource source = DustIcons.source(stack, colors);
		Optional<StyleParams> params = DustIcons.params(stack);
		// Voided: the redstone shape's texels show the end portal sky in palette shades.
		if (VoidedRenderer.isVoided(style) && VoidedRenderer.appendItemLayer(state, DustIcons.SOURCE_TEXTURE, colors,
			VoidedRenderer.settings(source, style, params), baseProperties, baseTransform, displayContext)) {
			return;
		}
		// Echoing: the redstone shape shows the lit sculk frame plus its full-bright specks.
		Optional<CustomTrimTextureCache.EchoKey> echoBase = EchoingTrims.key(DustIcons.SOURCE_TEXTURE, style, params, palette, false);
		if (echoBase.isPresent() && ItemTrimLayers.appendTexture(state, stack, echoBase.get(), DustIcons.iconLook(stack), baseProperties, baseTransform, displayContext)) {
			EchoingTrims.key(DustIcons.SOURCE_TEXTURE, style, params, palette, true).ifPresent(glow ->
				ItemTrimLayers.appendOverlay(state, DustIcons.SOURCE_TEXTURE, glow, 0xFFFFFFFF, baseProperties, baseTransform, displayContext));
			return;
		}
		// Slime: the redstone shape recolored by the scrolling gradient.
		Optional<CustomTrimTextureCache.SlimeKey> slime = SlimeTrims.key(DustIcons.SOURCE_TEXTURE, source, style, params, palette, CustomTrimTextureCache.Kind.DUST_ICON);
		if (slime.isPresent() && ItemTrimLayers.appendTexture(state, stack, slime.get(), DustIcons.iconLook(stack), baseProperties, baseTransform, displayContext)) {
			return;
		}
		// Magmatic / gateway: the icon's pixels are recolored from this frame (alpha of the vanilla icon = the shape);
		// else the palette, pulsed (see StyleRenderer#paletteKey).
		CustomTrimTextureCache.TextureKey key = LavaTrims.animated(source, style, params)
			.<CustomTrimTextureCache.TextureKey>flatMap(effect -> LavaTrims.key(DustIcons.SOURCE_TEXTURE, colors, LavaTrims.range(effect), effect).map(k -> k))
			.orElseGet(() -> StyleRenderer.paletteKey(DustIcons.SOURCE_TEXTURE, style, params, source, colors, CustomTrimTextureCache.Kind.DUST_ICON));
		if (ItemTrimLayers.appendTexture(state, stack, key, DustIcons.iconLook(stack), baseProperties, baseTransform, displayContext)) {
			DustIcons.iconOverlay(stack, colors).ifPresent(mask -> ItemTrimLayers.appendOverlay(state, DustIcons.SOURCE_TEXTURE, mask,
				TrimOverlays.color(mask, style, params, colors), baseProperties, baseTransform, displayContext));
			return;
		}
		wrapped.update(state, stack, resolver, displayContext, level, owner, seed);
	}
}
