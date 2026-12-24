package io.github.mackle449.trimsgalore.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.math.Quadrant;
import io.github.mackle449.trimsgalore.TrimsGalore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.resources.Identifier;
import org.joml.Vector3fc;

/**
 * Item-icon trim quads that sample a standalone runtime texture (a {@link CustomTrimTextureCache} entry)
 * instead of the items atlas. Each quad's {@link BakedQuad.MaterialInfo} carries
 * {@code RenderTypes.itemCutout(textureId)} (and the glint variants), and vanilla's item renderer picks the
 * render type per quad, so these draw through the normal item path with no mixin.
 *
 * <p>A trim style needs two variants of the same geometry: tinted (tint index 0, so a layer tint can scale the
 * brightness) and emissive (full-bright light emission). Unstyled icons use {@link Variant#PLAIN}, exactly the
 * quads they always had. A style overlay frame ({@link #getOverlay}) is tinted, emissive and always translucent,
 * with the trim's geometry (its frames are mostly transparent, so their own alpha would give each frame other
 * quads). Quads are cached per texture id (and variant and shape) and dropped when the cache releases that id (ids are
 * reused, see {@link IdPool}). Render thread only.
 */
public final class ItemTrimQuads {
	/** Maps FaceBakery's sprite-relative UVs 1:1 onto a whole texture (u0 = v0 = 0, u1 = v1 = 1). */
	private static TextureAtlasSprite unitSprite;

	private static final ModelBaker.Interner NO_INTERNING = new ModelBaker.Interner() {
		@Override
		public Vector3fc vector(Vector3fc vector) {
			return vector;
		}

		@Override
		public BakedQuad.MaterialInfo materialInfo(BakedQuad.MaterialInfo info) {
			return info;
		}
	};

	public record Baked(ItemQuads quads, Supplier<Vector3fc[]> extents) {
	}

	/** How the quads take a style: tinted reads layer tint 0; {@code lightEmission} 15 is full-bright. */
	public record Variant(boolean tinted, int lightEmission) {
		public static final Variant PLAIN = new Variant(false, 0);

		/** The variant a style look needs. */
		public static Variant of(StyleRenderer.Look look) {
			return new Variant(look.animated() || look.color() != -1, look.lightEmission());
		}
	}

	private record Key(Variant variant, TrimShape shape) {
	}

	/** Trim and dust quads by texture id: one bake per (variant, shape) the texture has shown. */
	private final Map<Identifier, Map<Key, Baked>> byTexture = new HashMap<>();
	/** Overlay quads by texture id: they take the base trim's shape, whatever the frame. */
	private final Map<Identifier, Map<Variant, Baked>> overlays = new HashMap<>();
	private final CustomTrimTextureCache cache;

	public ItemTrimQuads(CustomTrimTextureCache cache) {
		this.cache = cache;
		cache.addReleaseListener(id -> {
			byTexture.remove(id);
			overlays.remove(id);
		});
	}

	/** Quads for a live cache entry; {@code pixels} supplies its image if the cache doesn't know its shape (not retained). */
	public Baked get(Identifier textureId, Supplier<NativeImage> pixels) {
		return get(textureId, Variant.PLAIN, pixels);
	}

	/**
	 * As {@link #get(Identifier, Supplier)} for a style variant. A repainted texture keeps its quads while the new
	 * frame leaves the same texels clear (and is as translucent); another shape is baked once and kept too.
	 */
	public Baked get(Identifier textureId, Variant variant, Supplier<NativeImage> pixels) {
		TrimShape shape = cache.shape(textureId).orElseGet(() -> shapeOf(pixels.get()));
		return byTexture.computeIfAbsent(textureId, id -> new HashMap<>(4))
			.computeIfAbsent(new Key(variant, shape), key -> bake(textureId, shape, variant));
	}

	public static Baked bake(Identifier textureId, NativeImage image) {
		return bake(textureId, image, Variant.PLAIN);
	}

	/** The tint index 0 / light emission 15 / translucent quads an overlay frame draws with, on the trim's shape. */
	public static final Variant OVERLAY = new Variant(true, StyleRenderer.MAX_LIGHT);
	/** The same quads taking world light (a twinkling overlay with glow off). */
	public static final Variant OVERLAY_WORLD = new Variant(true, 0);

	/**
	 * Quads for a live overlay frame texture, shaped like the trim it covers ({@code geometry}: the base trim's alpha,
	 * 0 = no quad), cached like trim quads until the cache releases the texture id.
	 */
	public Baked getOverlay(Identifier textureId, CustomTrimTextureCache.AlphaMask geometry) {
		return getOverlay(textureId, geometry, true);
	}

	/** As {@link #getOverlay(Identifier, CustomTrimTextureCache.AlphaMask)}; {@code fullBright} false takes world light. */
	public Baked getOverlay(Identifier textureId, CustomTrimTextureCache.AlphaMask geometry, boolean fullBright) {
		Variant variant = fullBright ? OVERLAY : OVERLAY_WORLD;
		return overlays.computeIfAbsent(textureId, id -> new HashMap<>(2))
			.computeIfAbsent(variant, v -> bake(textureId, geometry.width(), geometry.height(),
				(x, y) -> geometry.alpha()[y * geometry.width() + x] == 0, true, v));
	}

	public static Baked bake(Identifier textureId, NativeImage image, Variant variant) {
		return bake(textureId, shapeOf(image), variant);
	}

	private static Baked bake(Identifier textureId, TrimShape shape, Variant variant) {
		return bake(textureId, shape.width(), shape.height(), (x, y) -> shape.transparent().get(y * shape.width() + x),
			shape.translucent(), variant);
	}

	private static TrimShape shapeOf(NativeImage image) {
		int width = image.getWidth();
		int[] argb = new int[width * image.getHeight()];
		for (int i = 0; i < argb.length; i++) {
			argb[i] = image.getPixel(i % width, i / width);
		}
		return TrimShape.of(width, image.getHeight(), argb);
	}

	private static Baked bake(Identifier textureId, int width, int height, ItemTrimGeometry.AlphaMask transparent,
		boolean translucent, Variant variant) {
		BakedQuad.MaterialInfo material = new BakedQuad.MaterialInfo(
			unitSprite(),
			translucent ? ChunkSectionLayer.TRANSLUCENT : ChunkSectionLayer.CUTOUT,
			translucent ? RenderTypes.itemTranslucent(textureId) : RenderTypes.itemCutout(textureId),
			translucent ? RenderTypes.itemTranslucentGlint(textureId) : RenderTypes.itemCutoutGlint(textureId),
			translucent ? RenderTypes.itemTranslucentGlintSpecial(textureId) : RenderTypes.itemCutoutGlintSpecial(textureId),
			// The palette is already baked into the texture; a style's brightness comes in as layer tint 0.
			variant.tinted() ? 0 : -1,
			null,
			variant.lightEmission());
		List<BakedQuad> quads = new ArrayList<>();
		for (ItemTrimGeometry.Face face : ItemTrimGeometry.faces(width, height, transparent)) {
			quads.add(FaceBakery.bakeQuad(NO_INTERNING, face.from(), face.to(),
				new CuboidFace.UVs(face.u0(), face.v0(), face.u1(), face.v1()), Quadrant.R0, material,
				face.direction(), BlockModelRotation.IDENTITY, null));
		}
		Vector3fc[] extents = CuboidItemModelWrapper.computeExtents(quads);
		return new Baked(ItemQuads.split(quads), () -> extents);
	}

	private static TextureAtlasSprite unitSprite() {
		if (unitSprite == null) {
			Identifier id = TrimsGalore.id("custom_trim_unit");
			SpriteContents contents = new SpriteContents(id, new FrameSize(1, 1), new NativeImage(1, 1, false));
			// TextureAtlasSprite's constructor is protected; an anonymous subclass is the only way to make one
			// outside an atlas. Atlas 1x1 at (0,0), no padding => u0 = v0 = 0 and u1 = v1 = 1.
			unitSprite = new TextureAtlasSprite(id, contents, 1, 1, 0, 0, 0) {
			};
		}
		return unitSprite;
	}
}
