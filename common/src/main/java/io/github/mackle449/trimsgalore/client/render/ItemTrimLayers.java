package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.client.render.echoing.EchoingTrims;
import io.github.mackle449.trimsgalore.client.render.slime.SlimeTrims;
import io.github.mackle449.trimsgalore.client.render.overlay.OverlayMask;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedRenderer;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.ResolvedTrim;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimResolver;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import org.joml.Matrix4fc;

/**
 * Loader-free half of the item-icon path: decides whether a stack needs our trim layer and appends it to an
 * {@link ItemStackRenderState}. The loader-specific model wrapper only calls {@link #customPalette} and
 * {@link #appendLayer}.
 */
public final class ItemTrimLayers {
	private static ItemTrimQuads quads;

	private ItemTrimLayers() {
	}

	/**
	 * The custom palette to draw if the stack's resolved trim is {@link PaletteSource.Colors},
	 * {@link PaletteSource.None} (a special trim's preset palette, {@link SpecialPresets}; else trim_base) or
	 * {@link PaletteSource.Blend} (blended for the item's {@code minecraft:equippable} asset, so gold dust on gold
	 * armor takes the darker palette as vanilla's icon {@code select} does), a design's {@link PaletteSource.Ref}
	 * (likewise darker on its own material's armor), or a styled vanilla pattern's {@code Ref} (its palette as is: the
	 * style needs our layer); else vanilla handles it.
	 */
	public static Optional<TrimPalette> customPalette(ItemStack stack) {
		return customPalette(stack, TrimResolver.resolve(stack));
	}

	/** As {@link #customPalette(ItemStack)} with the stack's trim already resolved (one item update resolves it once). */
	public static Optional<TrimPalette> customPalette(ItemStack stack, Optional<ResolvedTrim> resolved) {
		return resolved.flatMap(trim -> switch (trim.palette()) {
			case PaletteSource.Colors colors -> Optional.of(colors.palette());
			case PaletteSource.Blend blend -> BlendPaletteResolver.resolve(blend.composition(), equipmentAssetId(stack));
			case PaletteSource.None none -> SpecialPresets.palette(none, trim.style())
				.or(() -> BlendPaletteResolver.palette(ArmorTrimTextures.BASE_PALETTE));
			case PaletteSource.Ref ref -> trim.pattern() instanceof PatternSource.Design
				? BlendPaletteResolver.refPalette(ref.paletteId(), equipmentAssetId(stack))
				: trim.style().isPresent() ? BlendPaletteResolver.palette(ref.paletteId()) : Optional.empty();
		});
	}

	/** The style look for a trimmed stack's icon layer, now ({@link StyleRenderer.Look#NONE} if unstyled). */
	public static StyleRenderer.Look trimLook(ItemStack stack) {
		return trimLook(TrimResolver.resolve(stack));
	}

	/** As {@link #trimLook(ItemStack)} for a resolved trim. */
	public static StyleRenderer.Look trimLook(Optional<ResolvedTrim> trim) {
		return StyleRenderer.look(trim.flatMap(ResolvedTrim::style), trim.flatMap(ResolvedTrim::params), trim.map(ResolvedTrim::glow).orElse(false));
	}

	/** The overlay pass of a trimmed stack's style (twinkling), if any. */
	public static Optional<OverlayMask> trimOverlay(ItemStack stack) {
		return TrimResolver.resolve(stack).flatMap(trim -> StyleRenderer.overlay(trim.palette(), trim.style(), trim.params()));
	}

	/** The id of the stack's {@code minecraft:equippable} asset, if any. */
	public static Optional<Identifier> equipmentAssetId(ItemStack stack) {
		return Optional.ofNullable(stack.get(DataComponents.EQUIPPABLE))
			.flatMap(Equippable::assetId)
			.map(ResourceKey::identifier);
	}

	/**
	 * Vanilla's item trim texture for an equipment slot (the {@code layer1} of its {@code *_trim} item models).
	 * Item icons use one texture per slot regardless of pattern.
	 */
	public static Optional<Identifier> baseTexture(EquipmentSlot slot) {
		String name = switch (slot) {
			case HEAD -> "helmet";
			case CHEST -> "chestplate";
			case LEGS -> "leggings";
			case FEET -> "boots";
			default -> null;
		};
		return Optional.ofNullable(name).map(n -> Identifier.withDefaultNamespace("trims/items/" + n + "_trim"));
	}

	/**
	 * Appends the custom trim layer (after the base model has filled its layers). Silently does nothing if the
	 * item has no armor slot or the texture can't be built: the item then shows untrimmed rather than broken.
	 */
	public static void appendLayer(ItemStackRenderState state, ItemStack stack, TrimPalette palette,
		ModelRenderProperties properties, Matrix4fc localTransform, ItemDisplayContext displayContext) {
		appendLayer(state, stack, palette, StyleRenderer.Look.NONE, properties, localTransform, displayContext);
	}

	/** As above, with the trim style's look applied to the trim layer only. */
	public static void appendLayer(ItemStackRenderState state, ItemStack stack, TrimPalette palette, StyleRenderer.Look look,
		ModelRenderProperties properties, Matrix4fc localTransform, ItemDisplayContext displayContext) {
		appendLayer(state, stack, TrimResolver.resolve(stack), palette, look, properties, localTransform, displayContext);
	}

	/** As above with the stack's trim already resolved. */
	public static void appendLayer(ItemStackRenderState state, ItemStack stack, Optional<ResolvedTrim> resolved,
		TrimPalette palette, StyleRenderer.Look look, ModelRenderProperties properties, Matrix4fc localTransform,
		ItemDisplayContext displayContext) {
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		if (equippable == null) {
			return;
		}
		Optional<Identifier> base = baseTexture(equippable.slot());
		if (base.isEmpty()) {
			return;
		}
		// Every palette kind arrives as colors: a special trim's is its preset palette (see customPalette).
		Optional<ResolvedTrim> voided = resolved.filter(t -> VoidedRenderer.isVoided(t.style()));
		if (voided.isPresent() && VoidedRenderer.appendItemLayer(state, base.get(), palette,
			VoidedRenderer.settings(voided.get().palette(), voided.get().style(), voided.get().params()), properties, localTransform,
			displayContext)) {
			return;
		}
		// Echoing: the lit sculk frame (specks come in appendTrimOverlay); Slime: the scrolling gradient; magmatic and
		// gateway: this frame's recolor of the same base; else the (pulsed) palette.
		CustomTrimTextureCache.TextureKey key = resolved
			.<CustomTrimTextureCache.TextureKey>flatMap(t -> EchoingTrims.key(base.get(), t.style(), t.params(), Optional.of(palette), false))
			.or(() -> resolved.flatMap(t -> SlimeTrims.key(base.get(), t.palette(), t.style(), t.params(), Optional.of(palette), CustomTrimTextureCache.Kind.TRIM))
				.map(k -> (CustomTrimTextureCache.TextureKey) k))
			.or(() -> resolved.flatMap(t -> LavaTrims.animated(t.palette(), t.style(), t.params())
				.flatMap(effect -> LavaTrims.key(base.get(), palette, LavaTrims.range(effect), effect))
				.map(k -> (CustomTrimTextureCache.TextureKey) k)))
			.orElseGet(() -> resolved
				.map(t -> StyleRenderer.paletteKey(base.get(), t.style(), t.params(), t.palette(), palette,
					CustomTrimTextureCache.Kind.TRIM))
				.orElseGet(() -> new CustomTrimTextureCache.Key(base.get(), palette)));
		appendTexture(state, stack, key, look, properties, localTransform, displayContext);
	}

	/**
	 * Appends a layer drawing the cached runtime texture for {@code key} (a trim or a dust icon); false (nothing
	 * appended) if it can't be built. GUI renders are cached by model identity, so the key is appended to it.
	 */
	public static boolean appendTexture(ItemStackRenderState state, ItemStack stack, CustomTrimTextureCache.TextureKey key,
		ModelRenderProperties properties, Matrix4fc localTransform, ItemDisplayContext displayContext) {
		return appendTexture(state, stack, key, StyleRenderer.Look.NONE, properties, localTransform, displayContext);
	}

	/**
	 * As above with a style look: glow bakes light emission into the quads (GUI items already draw full-bright, so it
	 * shows in the world: held, dropped, framed); an animated look (pulsing, magmatic) marks the render animated so the
	 * GUI item cache redraws it every frame.
	 */
	public static boolean appendTexture(ItemStackRenderState state, ItemStack stack, CustomTrimTextureCache.TextureKey key,
		StyleRenderer.Look look, ModelRenderProperties properties, Matrix4fc localTransform, ItemDisplayContext displayContext) {
		Minecraft minecraft = Minecraft.getInstance();
		CustomTrimTextureCache cache = CustomTrimTextures.cache();
		Optional<CustomTrimTextureCache.Entry> entry = cache.getOrBuild(minecraft.getResourceManager(), key);
		if (entry.isEmpty()) {
			return false;
		}
		Identifier textureId = entry.get().textureLocation();
		AbstractTexture texture = minecraft.getTextureManager().getTexture(textureId);
		if (!(texture instanceof DynamicTexture dynamic) || dynamic.getPixels() == null) {
			return false;
		}
		ItemTrimQuads.Variant variant = ItemTrimQuads.Variant.of(look);
		ItemTrimQuads.Baked baked = quads(cache).get(textureId, variant, dynamic::getPixels);
		// GUI item renders are cached by model identity; the key keeps two palettes from sharing a cached image.
		state.appendModelIdentityElement(key);
		if (!look.isNone()) {
			state.appendModelIdentityElement(variant);
			if (look.animated() && !StyleRenderer.reduced()) { // reduced effects: a static frame, cached like any icon
				state.setAnimated();
			}
		}
		ItemStackRenderState.LayerRenderState layer = state.newLayer();
		if (variant.tinted()) {
			layer.tintLayers().add(look.color());
		}
		if (stack.hasFoil()) {
			layer.setFoilType(ItemStackRenderState.FoilType.STANDARD);
		}
		layer.setExtents(baked.extents());
		layer.setLocalTransform(localTransform);
		properties.applyToLayer(layer, displayContext);
		layer.setQuads(baked.quads());
		return true;
	}

	/**
	 * Appends the trim style's overlay layer over an armor icon's trim layer (call after {@link #appendLayer}); does
	 * nothing if the style has no overlay.
	 */
	public static void appendTrimOverlay(ItemStackRenderState state, ItemStack stack, TrimPalette palette,
		ModelRenderProperties properties, Matrix4fc localTransform, ItemDisplayContext displayContext) {
		appendTrimOverlay(state, stack, TrimResolver.resolve(stack), palette, properties, localTransform, displayContext);
	}

	/** As above with the stack's trim already resolved. */
	public static void appendTrimOverlay(ItemStackRenderState state, ItemStack stack, Optional<ResolvedTrim> resolved,
		TrimPalette palette, ModelRenderProperties properties, Matrix4fc localTransform, ItemDisplayContext displayContext) {
		Optional<OverlayMask> mask = resolved.flatMap(trim ->
			StyleRenderer.overlay(trim.palette(), trim.style(), trim.params(), Optional.of(palette)));
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		if (equippable == null) {
			return;
		}
		// Echoing: the full-bright speck frame (full color, untinted) over the sculk base.
		Optional<Identifier> echoBase = baseTexture(equippable.slot());
		Optional<CustomTrimTextureCache.EchoKey> echo = resolved.flatMap(t -> echoBase.flatMap(b ->
			EchoingTrims.key(b, t.style(), t.params(), Optional.of(palette), true)));
		if (echo.isPresent()) {
			appendOverlay(state, echoBase.get(), echo.get(), 0xFFFFFFFF, properties, localTransform, displayContext);
			return;
		}
		if (mask.isEmpty()) {
			return;
		}
		baseTexture(equippable.slot()).ifPresent(base ->
			appendOverlay(state, base, mask.get(),
				TrimOverlays.color(mask.get(), resolved.flatMap(ResolvedTrim::style), resolved.flatMap(ResolvedTrim::params), palette),
				properties, localTransform, displayContext));
	}

	/**
	 * Appends an overlay layer: the current frame of {@code mask} over {@code baseTexture}'s trim pixels, tinted
	 * {@code color}, full-bright (light emission 15) and translucent. The render is marked animated (unless effects are reduced) and the frame key
	 * joins the model identity, so GUI item caching redraws it every frame. False if a texture can't be built.
	 */
	public static boolean appendOverlay(ItemStackRenderState state, Identifier baseTexture, OverlayMask mask, int color,
		ModelRenderProperties properties, Matrix4fc localTransform, ItemDisplayContext displayContext) {
		return appendOverlay(state, baseTexture, new CustomTrimTextureCache.OverlayKey(baseTexture, mask, TrimOverlays.frameNow(mask)),
			color, mask.fullBright(), properties, localTransform, displayContext);
	}

	/**
	 * As above for any overlay frame key over {@code baseTexture}'s trim shape (a twinkling mask frame, tinted; or an
	 * Echoing speck frame, full color with {@code color} white).
	 */
	public static boolean appendOverlay(ItemStackRenderState state, Identifier baseTexture, CustomTrimTextureCache.TextureKey key,
		int color, ModelRenderProperties properties, Matrix4fc localTransform, ItemDisplayContext displayContext) {
		return appendOverlay(state, baseTexture, key, color, true, properties, localTransform, displayContext);
	}

	/** As above; {@code fullBright} false draws the overlay with world light (twinkling {@code glow} off). */
	public static boolean appendOverlay(ItemStackRenderState state, Identifier baseTexture, CustomTrimTextureCache.TextureKey key,
		int color, boolean fullBright, ModelRenderProperties properties, Matrix4fc localTransform, ItemDisplayContext displayContext) {
		Minecraft minecraft = Minecraft.getInstance();
		CustomTrimTextureCache cache = CustomTrimTextures.cache();
		Optional<CustomTrimTextureCache.AlphaMask> geometry = cache.trimAlpha(minecraft.getResourceManager(), baseTexture);
		if (geometry.isEmpty()) {
			return false;
		}
		Optional<CustomTrimTextureCache.Entry> entry = cache.getOrBuild(minecraft.getResourceManager(), key);
		if (entry.isEmpty()) {
			return false;
		}
		ItemTrimQuads.Baked baked = quads(cache).getOverlay(entry.get().textureLocation(), geometry.get(), fullBright);
		state.appendModelIdentityElement(key);
		state.appendModelIdentityElement(color);
		state.appendModelIdentityElement(fullBright);
		if (!StyleRenderer.reduced()) {
			state.setAnimated();
		}
		ItemStackRenderState.LayerRenderState layer = state.newLayer();
		layer.tintLayers().add(color);
		layer.setExtents(baked.extents());
		layer.setLocalTransform(localTransform);
		properties.applyToLayer(layer, displayContext);
		layer.setQuads(baked.quads());
		return true;
	}

	private static ItemTrimQuads quads(CustomTrimTextureCache cache) {
		if (quads == null) {
			quads = new ItemTrimQuads(cache);
		}
		return quads;
	}
}
