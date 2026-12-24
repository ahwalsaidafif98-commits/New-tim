package io.github.mackle449.trimsgalore.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.mackle449.trimsgalore.client.mixin.RenderTypeAccessor;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingTrims;
import io.github.mackle449.trimsgalore.client.render.overlay.OverlayMask;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.ResolvedTrim;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Draws a style's {@link OverlayMask} as a second pass over the trim, everywhere the trim draws. The overlay frame
 * texture (white, alpha = intensity; see {@link CustomTrimTextureCache.OverlayKey}) is tinted by
 * {@link StyleRenderer#overlayTint} (twinkling: the palette's lightest shade; other overlays: palette
 * index 0) and drawn full-bright with translucent blending.
 *
 * <p>Render type: translucent, no custom shader. Items use {@code RenderTypes.itemTranslucent} (with light emission
 * 15). Worn armor uses {@link #wornRenderType}: vanilla's {@code entity_translucent} setup (pipeline and OIT set) plus
 * armor's {@code VIEW_OFFSET_Z_LAYERING}, because the armor and trim render types draw pulled toward the camera
 * and a plain {@code entityTranslucent} pass loses the depth test against them (nothing shows). Additive vanilla
 * types ({@code eyes}, {@code lightning}) ignore texture alpha, so they could not mask by intensity without
 * premultiplied textures.
 *
 * <p>The frame is {@code mask.frameAt(StyleRenderer.clientTime())}, the same clock pulsing uses, so armor, icons
 * and the dust icon stay in sync. Render thread only.
 */
public final class TrimOverlays {
	/** One render type per overlay texture id; ids are a bounded pool ({@link IdPool}), so this stays small. */
	private static final Map<Identifier, RenderType> WORN_RENDER_TYPES = new HashMap<>();

	private TrimOverlays() {
	}

	/** {@code entity_translucent} with armor's view-offset layering, sampling {@code texture}. */
	public static RenderType wornRenderType(Identifier texture) {
		return WORN_RENDER_TYPES.computeIfAbsent(texture, id -> RenderTypeAccessor.trimsgalore$create("trimsgalore_trim_overlay",
			RenderSetup.builder(RenderPipelines.ENTITY_TRANSLUCENT)
				.setOitPipelines(RenderPipelines.OIT_ENTITY)
				.withTexture("Sampler0", id)
				.useLightmap()
				.useOverlay()
				.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
				.sortOnUpload()
				.setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
				.createRenderSetup()));
	}

	/** The frame of {@code mask} to show now. */
	public static long frameNow(OverlayMask mask) {
		return mask.frameAt(StyleRenderer.clientTime());
	}

	/** The overlay's vertex color for a style and palette ({@link StyleRenderer#overlayTint}); index 0 if unstyled. */
	public static int color(OverlayMask mask, Optional<Holder<TrimStyle>> style, TrimPalette palette) {
		return color(mask, style, Optional.empty(), palette);
	}

	/** As {@link #color(OverlayMask, Optional, TrimPalette)} with the trim's params (the twinkling sparkle color). */
	public static int color(OverlayMask mask, Optional<Holder<TrimStyle>> style, Optional<StyleParams> params, TrimPalette palette) {
		if (mask.colored()) {
			return 0xFFFFFFFF; // the frame carries its own colors
		}
		return StyleSettings.effect(style, params).map(e -> StyleRenderer.overlayTint(e, palette)).orElse(ARGB.opaque(palette.color(0)));
	}

	/**
	 * The palette a worn trim draws with, read as colors (Ref palettes are read from resources; a design's takes the
	 * asset's darker variant, {@link BlendPaletteResolver#refPalette}): a special trim
	 * ({@code None} on a special style) takes its preset palette ({@link SpecialPresets}); any other {@code None}
	 * (or a preset that can't be read) takes trim_base.
	 */
	public static Optional<TrimPalette> palette(ResolvedTrim trim, Optional<Identifier> equipmentAssetId) {
		return switch (trim.palette()) {
			case PaletteSource.Ref ref -> trim.pattern() instanceof PatternSource.Design
				? BlendPaletteResolver.refPalette(ref.paletteId(), equipmentAssetId)
				: BlendPaletteResolver.palette(ref.paletteId());
			case PaletteSource.Colors colors -> Optional.of(colors.palette());
			case PaletteSource.Blend blend -> BlendPaletteResolver.resolve(blend.composition(), equipmentAssetId);
			case PaletteSource.None none -> SpecialPresets.palette(none, trim.style())
				.or(() -> BlendPaletteResolver.palette(ArmorTrimTextures.BASE_PALETTE));
		};
	}

	/**
	 * Submits the overlay pass for a worn trim layer, right after the trim's own submit and with the same model,
	 * state and pose. Does nothing if the trim is unstyled, has no overlay, or a texture can't be built.
	 */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void submitWorn(OrderedSubmitNodeCollector collector, Model model, Object state, PoseStack poseStack,
		ResolvedTrim trim, Identifier baseTexture, Optional<Identifier> equipmentAssetId, int outlineColor) {
		submitWorn(collector, model, state, poseStack, trim, baseTexture, equipmentAssetId, outlineColor, StyleRenderer.FULL_BRIGHT);
	}

	/**
	 * As above with the trim layer's packed light: a mask that is not {@link OverlayMask#fullBright} (twinkling
	 * {@code glow} off) takes it instead of full-bright. Under a shader pack, twinkling sparkles then draw again in the
	 * emissive pass ({@link ShaderGlow}).
	 */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void submitWorn(OrderedSubmitNodeCollector collector, Model model, Object state, PoseStack poseStack,
		ResolvedTrim trim, Identifier baseTexture, Optional<Identifier> equipmentAssetId, int outlineColor, int packedLight) {
		// Echoing draws full-color speck/bloom frames in this same pass (per wearer while blooming).
		if (EchoingTrims.submitWorn(collector, model, state, poseStack, trim, baseTexture, equipmentAssetId, outlineColor)) {
			return;
		}
		Optional<TrimPalette> palette = palette(trim, equipmentAssetId);
		if (palette.isEmpty()) {
			return;
		}
		Optional<OverlayMask> mask = StyleRenderer.overlay(trim.palette(), trim.style(), trim.params(), palette);
		if (mask.isEmpty()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		CustomTrimTextureCache.OverlayKey key =
			new CustomTrimTextureCache.OverlayKey(baseTexture, mask.get(), frameNow(mask.get()));
		Optional<CustomTrimTextureCache.Entry> entry = CustomTrimTextures.cache().getOrBuild(minecraft.getResourceManager(), key);
		if (entry.isEmpty()) {
			return;
		}
		RenderType renderType = wornRenderType(entry.get().textureLocation());
		int tint = color(mask.get(), trim.style(), trim.params(), palette.get());
		collector.submitModel(model, state, poseStack, renderType, mask.get().fullBright() ? StyleRenderer.FULL_BRIGHT : packedLight,
			OverlayTexture.NO_OVERLAY, tint, entry.get(), outlineColor);
		// The same frame is the sparkle mask of the shader-pack pass: it adds over the sparkles only.
		ShaderGlow.Pass pass = ShaderGlow.passNow(trim);
		if (pass.part() == ShaderGlow.Part.SPARKLES) {
			ShaderGlow.submit(pass, collector, model, state, poseStack, entry.get().textureLocation(), entry.get(), tint);
		}
	}
}
