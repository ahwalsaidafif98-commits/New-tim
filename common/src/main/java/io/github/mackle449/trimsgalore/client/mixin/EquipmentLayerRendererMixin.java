package io.github.mackle449.trimsgalore.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.ArmorTrimTextures;
import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.LavaTrims;
import io.github.mackle449.trimsgalore.client.render.ShaderGlow;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.TrimOverlays;
import io.github.mackle449.trimsgalore.client.render.SpecialPresets;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingTrims;
import io.github.mackle449.trimsgalore.client.render.slime.SlimeTrims;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedRenderer;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.ResolvedTrim;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimResolver;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Why: vanilla reads only {@code minecraft:trim} and builds trim textures from a registry material; there is no
 * data or API route to render {@code trimsgalore:trim} (custom palettes) on worn armor, so two minimal
 * MixinExtras wraps in {@code renderLayers} substitute our resolved trim. A third wrap, on the trim layer's
 * {@code submitModel}, applies the trim style's light and submits the style's overlay pass right after
 * the trim (no API exposes those per layer or adds a pass to it); glowing, gateway and magmatic trims also get the
 * shader-pack pass ({@code ShaderGlow}) there. Magmatic trims also swap the texture handle for
 * the lava-recolored frame in the texture wrap (a special trim draws its preset palette), Echoing trims for the sculk frame (its overlay goes through the same
 * overlay call, which also receives the entity's render state, so no extra mixin finds the wearer). A drawn design takes the same wraps with a generated base texture. A Voided trim replaces the trim submit with its
 * end-portal texel mesh ({@code VoidedRenderer}). Stacks without
 * our component never touch the shared ref, so they take the untouched vanilla path.
 */
@Mixin(EquipmentLayerRenderer.class)
public class EquipmentLayerRendererMixin {
	private static final String RENDER_LAYERS = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
		+ "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;"
		+ "Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;"
		+ "Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V";

	/** Palette id on the synthetic material; never looked up because the texture wrap below bypasses vanilla. */
	private static final TrimMaterial SENTINEL_MATERIAL =
		new TrimMaterial(TrimsGalore.id("custom"), Component.empty());

	private static boolean loggedFallback;

	/** Pattern on the synthetic trim of a drawn design; its texture is never looked up (the texture wrap bypasses vanilla). */
	private static final Holder<TrimPattern> SENTINEL_PATTERN =
		Holder.direct(new TrimPattern(TrimsGalore.id("design"), Component.empty(), false));

	@WrapOperation(
		method = RENDER_LAYERS,
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"))
	private Object trimsgalore$resolveTrim(
		ItemStack stack, DataComponentType<?> type, Operation<Object> original,
		@Share("trimsgalore$resolved") LocalRef<ResolvedTrim> resolved
	) {
		if (type == DataComponents.TRIM && stack.has(TrimsGaloreComponents.TRIM.get())) {
			ResolvedTrim trim = TrimResolver.resolve(stack).orElse(null);
			if (trim != null) {
				resolved.set(trim);
				Holder<TrimPattern> pattern = switch (trim.pattern()) {
					case PatternSource.Vanilla vanilla -> vanilla.pattern();
					case PatternSource.Design design -> SENTINEL_PATTERN;
				};
				return new ArmorTrim(Holder.direct(SENTINEL_MATERIAL), pattern);
			}
		}
		return original.call(stack, type);
	}

	@WrapOperation(
		method = RENDER_LAYERS,
		at = @At(value = "INVOKE", ordinal = 1,
			target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;"))
	private Object trimsgalore$customTrimTexture(
		Function<Object, Object> lookup, Object key, Operation<Object> original,
		@Share("trimsgalore$resolved") LocalRef<ResolvedTrim> resolved,
		@Local(argsOnly = true) EquipmentClientInfo.LayerType layerType,
		@Local(argsOnly = true) ResourceKey<EquipmentAsset> assetKey
	) {
		ResolvedTrim trim = resolved.get();
		if (trim == null) {
			return original.call(lookup, key);
		}
		Minecraft minecraft = Minecraft.getInstance();
		PalettedTextureManager palettes = minecraft.getPalettedTextureManager();
		Identifier base = ArmorTrimTextures.baseTexture(trim, layerType);
		// Styles and designs read every palette kind as colors; a special trim's is its preset palette (SpecialPresets).
		Optional<TrimPalette> colors = trim.style().isPresent() || trim.pattern() instanceof PatternSource.Design
			? TrimOverlays.palette(trim, Optional.of(assetKey.identifier())) : Optional.empty();
		// Echoing: the lit sculk frame (ranks onto the palette).
		Optional<Object> echo = EchoingTrims.wornBaseKey(trim, base, Optional.of(assetKey.identifier()))
			.flatMap(echoKey -> CustomTrimTextures.cache().getOrBuild(minecraft.getResourceManager(), echoKey))
			.map(entry -> (Object) entry);
		if (echo.isPresent()) {
			return echo.get();
		}
		// Slime: the trim texture recolored by the scrolling gradient.
		Optional<Object> slime = SlimeTrims.key(base, trim.palette(), trim.style(), trim.params(), colors,
				io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache.Kind.TRIM)
			.flatMap(slimeKey -> CustomTrimTextures.cache().getOrBuild(minecraft.getResourceManager(), slimeKey))
			.map(entry -> (Object) entry);
		if (slime.isPresent()) {
			return slime.get();
		}
		// Magmatic / gateway: the trim texture is this frame's recolor (palette-specific); else as below.
		Optional<Object> lava = LavaTrims.animated(trim.palette(), trim.style(), trim.params()).flatMap(effect -> colors
			.flatMap(palette -> LavaTrims.key(base, palette, LavaTrims.range(effect), effect))
			.flatMap(lavaKey -> CustomTrimTextures.cache().getOrBuild(minecraft.getResourceManager(), lavaKey))
			.map(entry -> (Object) entry));
		if (lava.isPresent()) {
			return lava.get();
		}
		// Pulsing: the palette read as colors (a Ref too), slid toward its darkest color for now.
		Optional<Object> pulsed = StyleRenderer.isPulsing(trim.style())
			? colors
				.map(palette -> StyleRenderer.paletteKey(base, trim.style(), trim.params(), trim.palette(), palette,
					io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache.Kind.TRIM))
				.flatMap(pulseKey -> CustomTrimTextures.cache().getOrBuild(minecraft.getResourceManager(), pulseKey))
				.map(entry -> (Object) entry)
			: Optional.empty();
		if (pulsed.isPresent()) {
			return pulsed.get();
		}
		if (trim.pattern() instanceof PatternSource.Design) {
			// A generated base has no resource texture, so vanilla's paletted manager can't map it: every palette kind
			// is read as colors and goes through our cache (plain gray if the palette can't be read).
			TrimPalette palette = colors.orElse(ArmorTrimTextures.GRAY_PALETTE);
			return CustomTrimTextures.cache().getOrBuild(minecraft.getResourceManager(), base, palette)
				.<Object>map(entry -> entry)
				.orElseGet(() -> original.call(lookup, key));
		}
		return ArmorTrimTextures.select(
			trim.palette(),
			paletteId -> palettes.getOrPrepare(base, paletteId),
			custom -> CustomTrimTextures.cache().getOrBuild(minecraft.getResourceManager(), base, custom),
			composition -> BlendPaletteResolver.resolve(composition, Optional.of(assetKey.identifier())),
			SpecialPresets.palette(trim.palette(), trim.style()),
			() -> {
				if (!loggedFallback) {
					loggedFallback = true;
					TrimsGalore.LOGGER.debug("Custom trim texture for {} unavailable; using vanilla trim_base palette", base);
				}
				return palettes.getOrPrepare(base, ArmorTrimTextures.BASE_PALETTE);
			});
	}

	/**
	 * The trim layer's submit ({@code submitModel} ordinal 1 in {@code renderLayers}: 0 is the armor layers' loop,
	 * 2 the trim glint). A trim with glow on draws full-bright, over its style's own look; pulsing changes the palette in the texture wrap, not here. Then its overlay pass, if it has one (twinkling). Unstyled trims pass their arguments
	 * through unchanged.
	 */
	@WrapOperation(
		method = RENDER_LAYERS,
		at = @At(value = "INVOKE", ordinal = 1,
			target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;"
				+ "Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;"
				+ "IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"))
	private void trimsgalore$styleTrimLayer(
		OrderedSubmitNodeCollector collector, Model<?> model, Object state, PoseStack poseStack, RenderType renderType,
		int packedLight, int packedOverlay, int color, UvMapping uvMapping, int outlineColor, Operation<Void> original,
		@Share("trimsgalore$resolved") LocalRef<ResolvedTrim> resolved,
		@Local(argsOnly = true) EquipmentClientInfo.LayerType layerType,
		@Local(argsOnly = true) ResourceKey<EquipmentAsset> assetKey,
		@Local(argsOnly = true) SubmitNodeCollector submits
	) {
		ResolvedTrim trim = resolved.get();
		// Voided: the trim's texels become an end-portal mesh drawn instead of the trim layer (falls back if unavailable).
		if (trim != null && VoidedRenderer.isVoided(trim.style())) {
			Optional<TrimPalette> palette = TrimOverlays.palette(trim, Optional.of(assetKey.identifier()));
			if (palette.isPresent() && VoidedRenderer.submitWorn(submits, collector, model, state, poseStack, palette.get(),
				VoidedRenderer.settings(trim.palette(), trim.style(), trim.params()), ArmorTrimTextures.baseTexture(trim, layerType))) {
				return;
			}
		}
		if (trim != null && (trim.style().isPresent() || trim.glow())) {
			packedLight = StyleRenderer.look(trim.style(), trim.params(), trim.glow()).light(packedLight);
		}
		original.call(collector, model, state, poseStack, renderType, packedLight, packedOverlay, color, uvMapping, outlineColor);
		// Under a shader pack the lightmap alone barely blooms: glowing, gateway and magmatic trims add an emissive pass
		// (no pack: nothing; twinkling and echoing add theirs with their overlay).
		if (trim != null && uvMapping instanceof PalettedTextureManager.Handle handle) {
			ShaderGlow.submitTrim(collector, model, state, poseStack, trim, handle.textureLocation(), uvMapping,
				ArmorTrimTextures.baseTexture(trim, layerType), Optional.of(assetKey.identifier()));
		}
		if (trim != null && trim.style().isPresent()) {
			TrimOverlays.submitWorn(collector, model, state, poseStack, trim,
				ArmorTrimTextures.baseTexture(trim, layerType),
				Optional.of(assetKey.identifier()), outlineColor);
		}
	}
}
