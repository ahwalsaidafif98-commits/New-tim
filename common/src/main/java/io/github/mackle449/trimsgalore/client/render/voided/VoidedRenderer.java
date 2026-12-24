package io.github.mackle449.trimsgalore.client.render.voided;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.IrisCompat;
import io.github.mackle449.trimsgalore.client.render.LruCache;
import io.github.mackle449.trimsgalore.client.render.ScaledGuiItems;
import io.github.mackle449.trimsgalore.client.render.SpecialPresets;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.StyleSettings;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Draws Voided trims: the trim's opaque texels as a {@link TrimTexelMesh} with {@link VoidedPipeline}'s render type,
 * in place of the trim layer. Worn armor walks the armor model's visible cubes (posed by the model's own
 * {@code setupAnim}); item icons, held, dropped and framed items and the dust icon add a special-model layer with the
 * item slab mesh. Meshes are cached per base texture (worn: per cube of the model too; cubes are stable within a baked
 * model), bounded, and cleared on resource reload; a drawn design's generated base is just another base texture. In
 * the world under a shader pack the same meshes draw through {@link VoidedProjected} instead ({@link VoidedRoute}).
 * Render thread only.
 */
public final class VoidedRenderer {
	/** Base textures with cached meshes (vanilla patterns x 2 layers fit; designs come and go). */
	private static final int MAX_BASE_TEXTURES = 96;
	/** Generated items are 1/16 block thick, centered: the layer slab spans z 7.5/16 to 8.5/16. */
	private static final float ITEM_Z_BACK = 7.5f / 16, ITEM_Z_FRONT = 8.5f / 16;

	private static final LruCache<Identifier, Map<ModelPart.Cube, CubeMesh>> WORN_MESHES = new LruCache<>(MAX_BASE_TEXTURES, m -> { });
	private static final LruCache<Identifier, float[]> ITEM_MESHES = new LruCache<>(MAX_BASE_TEXTURES, m -> { });

	/** Computed colors, shared by every piece and frame that asks for the same look. */
	private static final VoidedColorMemo COLORS = new VoidedColorMemo();
	/** Quads drawn by the last worn submit, per equipment model (the client GameTest's mesh stats, only while {@link #recordQuadStats}). */
	public static final Map<String, Integer> LAST_WORN_QUADS = new HashMap<>();
	/** Set by the client GameTest to fill {@link #LAST_WORN_QUADS} (off in play: it builds a string per piece per frame). */
	public static volatile boolean recordQuadStats;
	/** The worn draw's pose stack, reused (render thread only; {@link ModelPart#visit} leaves it balanced). */
	private static final PoseStack WORN_STACK = new PoseStack();

	/**
	 * A worn cube's mesh and the parts from the model root down to the cube's part ({@link #drawn}); both are stable for a
	 * cube of a baked model, so the part path is split and looked up once per cube instead of every frame.
	 */
	private record CubeMesh(float[] mesh, ModelPart[] chain) {
	}

	private VoidedRenderer() {
	}

	/**
	 * True if the style is Voided (the end_portal effect) and draws as such: false while trim effects are reduced, so
	 * every caller draws the ordinary trim in its palette (a special trim: the preset palette).
	 */
	public static boolean isVoided(Optional<Holder<TrimStyle>> style) {
		return style.isPresent() && style.get().value().effect() instanceof StyleEffect.EndPortal && !StyleRenderer.reduced();
	}

	/**
	 * The settings to draw with (brightness, nearest and farthest layer shades): the style's effect, the special preset
	 * for a special trim, then the trim's own params ({@link StyleSettings}); the defaults if it is not Voided.
	 */
	public static StyleEffect.EndPortal settings(PaletteSource source, Optional<Holder<TrimStyle>> style, Optional<StyleParams> params) {
		return StyleSettings.effect(source, style, params).orElse(null) instanceof StyleEffect.EndPortal e
			? e : new StyleEffect.EndPortal();
	}

	/**
	 * Vanilla's 16 layer colors (for the special preset palette), compiling the pipeline if needed; empty if it can't
	 * be built.
	 */
	public static Optional<float[]> vanillaColors() {
		if (!VoidedPipeline.ensureCompiled()) {
			return Optional.empty();
		}
		return VoidedPipeline.vanillaColors();
	}

	/**
	 * The 16 layer colors for a palette (a special trim's preset palette) and settings; empty if the pipeline can't
	 * be built.
	 */
	public static Optional<float[]> colors(TrimPalette palette, StyleEffect.EndPortal settings) {
		return colors(palette, settings, settings.anchor() == StyleEffect.EndPortal.Anchor.ARMOR);
	}

	/** As {@link #colors(TrimPalette, StyleEffect.EndPortal)}; {@code uvAnchor}: the shader reads the mesh's UV for the stars. */
	private static Optional<float[]> colors(TrimPalette palette, StyleEffect.EndPortal settings, boolean uvAnchor) {
		if (!VoidedPipeline.ensureCompiled()) {
			return Optional.empty();
		}
		return VoidedPipeline.vanillaColors().map(vanilla -> COLORS.get(palette, vanilla, settings, uvAnchor));
	}

	public static void clearCaches() {
		WORN_MESHES.clear();
		ITEM_MESHES.clear();
		COLORS.clear();
		VoidedProjected.reload();
	}

	/** How many offscreen star passes the shader pack route has drawn (for the client GameTest). */
	public static long projectedPaints() {
		return VoidedProjected.paints();
	}

	/**
	 * Draws the shader pack route's stars for the looks drawn last frame ({@link VoidedStarTargets}); called at the end of
	 * level extraction, before the world pass in which Iris would swap our program.
	 */
	public static void drawPackStars() {
		VoidedStarTargets.drawPending();
	}

	/** How a draw happening now reaches the screen; {@code gui} = a GUI draw. */
	private static VoidedRoute route(boolean gui) {
		IrisCompat.State iris = IrisCompat.state();
		return VoidedRoute.choose(iris, gui, iris == IrisCompat.State.PACK && IrisCompat.renderingShadowPass());
	}

	/** False only under a shader pack when the world route can't draw: the trim then draws unstyled everywhere. */
	private static boolean routable() {
		return !IrisCompat.shaderPackInUse() || VoidedProjected.available();
	}

	private static Optional<TrimTexelMesh.Mask> mask(Identifier baseTexture) {
		return CustomTrimTextures.cache().trimAlpha(Minecraft.getInstance().getResourceManager(), baseTexture)
			.map(alpha -> TrimTexelMesh.Mask.ofAlpha(alpha.width(), alpha.height(), alpha.alpha()));
	}

	// ---- worn ------------------------------------------------------------------------------------------------

	/**
	 * Submits a worn Voided trim layer in place of the normal trim submit. False (nothing submitted) if the pipeline or
	 * the base texture isn't available; the caller then draws the ordinary trim. Under an orthographic projection (a GUI
	 * entity preview; the world is always perspective) the mesh draws as {@link VoidedGuiView} describes.
	 */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static boolean submitWorn(SubmitNodeCollector submits, OrderedSubmitNodeCollector collector, Model model,
		Object state, PoseStack poseStack, TrimPalette palette, StyleEffect.EndPortal settings, Identifier baseTexture) {
		boolean armorAnchor = settings.anchor() == StyleEffect.EndPortal.Anchor.ARMOR;
		boolean gui = RenderSystem.getProjectionType() == ProjectionType.ORTHOGRAPHIC;
		// A screen-anchored preview feeds the stars a virtual camera's screen coordinate through the anchor attribute.
		boolean guiScreen = gui && !armorAnchor;
		Optional<float[]> colors = colors(palette, settings, armorAnchor || guiScreen);
		if (colors.isEmpty() || !routable()) {
			return false;
		}
		Map<ModelPart.Cube, CubeMesh> meshes = WORN_MESHES.getOrCreate(baseTexture, id -> new IdentityHashMap<>());
		if (meshes.isEmpty() && mask(baseTexture).isEmpty()) {
			return false;
		}
		// Asked once per piece, not per cube.
		VoidedRoute route = route(gui);
		if (route == VoidedRoute.NONE) {
			return true;
		}
		boolean projected = route == VoidedRoute.PROJECTED;
		// The pass's vertices: {@code underlay} = one of the projected route's passes under the color.
		Function<Boolean, SubmitNodeCollector.CustomGeometryRenderer> pass = underlay -> (pose, consumer) -> {
			model.setupAnim(state);
			PoseStack stack = WORN_STACK;
			stack.last().set(pose);
			GuiView view = gui ? GuiView.of(pose, guiScreen) : null;
			ModelPart root = model.root();
			Optional<TrimTexelMesh.Mask>[] mask = new Optional[1];
			int[] quads = {0};
			root.visit(stack, (cubePose, path, index, cube) -> {
				CubeMesh cached = meshes.get(cube);
				if (cached == null) {
					if (mask[0] == null) {
						mask[0] = mask(baseTexture);
					}
					cached = new CubeMesh(mask[0].map(m -> TrimTexelMesh.build(faces(cube), m, 0f)).orElse(new float[0]), chain(root, path));
					meshes.put(cube, cached);
				}
				if (!drawn(cached.chain())) {
					return;
				}
				float[] mesh = cached.mesh();
				if (underlay) {
					VoidedProjected.emitUnderlay(cubePose, consumer, mesh, 1f / 16f);
				} else if (projected) {
					VoidedProjected.emit(cubePose, consumer, mesh, 1f / 16f, 1f / 16f, colors.get());
				} else if (view == null) {
					emit(cubePose, consumer, mesh, 1f / 16f, armorAnchor ? 1f / 16f : 0f);
				} else {
					emitGui(cubePose, consumer, mesh, armorAnchor ? 1f / 16f : 0f, view);
				}
				quads[0] += TrimTexelMesh.quadCount(mesh);
			});
			if (recordQuadStats) {
				LAST_WORN_QUADS.put(baseTexture.getPath() + "@" + Integer.toHexString(System.identityHashCode(model)), quads[0]);
			}
		};
		if (projected) {
			for (VoidedProjected.Underlay under : VoidedProjected.Underlay.values()) {
				submits.order(under.order)
					.submitCustomGeometry(poseStack, VoidedProjected.underlayType(under, true), pass.apply(true));
			}
		}
		collector.submitCustomGeometry(poseStack,
			projected ? VoidedProjected.colorType(colors.get(), true) : VoidedPipeline.worn(colors.get()), pass.apply(false));
		return true;
	}

	/** The parts from {@code root} down to the part at {@code path} (as {@link ModelPart#visit} names it). */
	private static ModelPart[] chain(ModelPart root, String path) {
		List<ModelPart> parts = new ArrayList<>();
		ModelPart part = root;
		parts.add(part);
		for (String name : path.split("/")) {
			if (!name.isEmpty()) {
				part = part.getChild(name);
				parts.add(part);
			}
		}
		return parts.toArray(new ModelPart[0]);
	}

	/** Whether a cube's part and all its ancestors ({@link #chain}) render now. */
	private static boolean drawn(ModelPart[] chain) {
		for (ModelPart part : chain) {
			if (!part.visible) {
				return false;
			}
		}
		return !chain[chain.length - 1].skipDraw;
	}

	/** A cube's faces as plain arrays (positions in model pixels, as the polygons store them). */
	static List<TrimTexelMesh.Face> faces(ModelPart.Cube cube) {
		List<TrimTexelMesh.Face> faces = new ArrayList<>(cube.polygons.length);
		for (ModelPart.Polygon polygon : cube.polygons) {
			ModelPart.Vertex[] v = polygon.vertices();
			if (v.length != 4) {
				continue;
			}
			float[] xyz = new float[12];
			float[] uv = new float[8];
			for (int k = 0; k < 4; k++) {
				xyz[k * 3] = v[k].x();
				xyz[k * 3 + 1] = v[k].y();
				xyz[k * 3 + 2] = v[k].z();
				uv[k * 2] = v[k].u();
				uv[k * 2 + 1] = v[k].v();
			}
			Vector3fc n = polygon.normal();
			faces.add(new TrimTexelMesh.Face(xyz, uv, n.x(), n.y(), n.z()));
		}
		return faces;
	}

	/**
	 * Emits the mesh. The pipeline's second vertex attribute is the piece's own coordinates (blocks, {@code uvScale} per
	 * mesh unit; 0 = unused, screen anchor): the anchored shader reads it instead of the screen position, so the stars ride
	 * on the piece.
	 */
	private static void emit(PoseStack.Pose pose, VertexConsumer consumer, float[] mesh, float scale, float uvScale) {
		Matrix4fc matrix = pose.pose();
		for (int i = 0; i < mesh.length; i += 3) {
			float x = mesh[i] * uvScale;
			float y = mesh[i + 1] * uvScale;
			float z = mesh[i + 2] * uvScale;
			consumer.addVertex(matrix, mesh[i] * scale, mesh[i + 1] * scale, mesh[i + 2] * scale)
				.setUv(x + z, y + 0.5f * (x - z));
		}
	}

	/**
	 * A GUI preview's drawing parameters: its scale (framebuffer pixels per block, from the entity pose), the player's FOV
	 * and window aspect for screen-anchored stars ({@code screenUv}), and the depth lift ({@link VoidedGuiView}).
	 */
	private record GuiView(float pxPerBlock, float fovDegrees, float aspect, boolean screenUv, float lift) {
		static GuiView of(PoseStack.Pose pose, boolean screenUv) {
			float pxPerBlock = pose.pose().getScale(new Vector3f()).y();
			Minecraft mc = Minecraft.getInstance();
			float aspect = (float) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
			return new GuiView(pxPerBlock, mc.options.fov().get(), aspect, screenUv, VoidedGuiView.lift(pxPerBlock));
		}
	}

	/**
	 * {@link #emit} for a GUI preview: positions are posed here and lifted toward the viewer ({@code +z} under the GUI's
	 * orthographic projection, as vanilla's layering moves it); the UV is the virtual camera's screen coordinate for
	 * screen-anchored stars, else the piece's own coordinates.
	 */
	private static void emitGui(PoseStack.Pose pose, VertexConsumer consumer, float[] mesh, float uvScale, GuiView view) {
		Matrix4fc matrix = pose.pose();
		Vector3f p = new Vector3f();
		float[] screen = new float[2];
		for (int i = 0; i < mesh.length; i += 3) {
			matrix.transformPosition(mesh[i] / 16f, mesh[i + 1] / 16f, mesh[i + 2] / 16f, p);
			VertexConsumer vertex = consumer.addVertex(p.x, p.y, p.z + view.lift());
			if (view.screenUv()) {
				VoidedGuiView.screenUv(p.x, p.y, view.pxPerBlock(), view.fovDegrees(), view.aspect(), screen);
				vertex.setUv(screen[0], screen[1]);
			} else {
				float x = mesh[i] * uvScale, y = mesh[i + 1] * uvScale, z = mesh[i + 2] * uvScale;
				vertex.setUv(x + z, y + 0.5f * (x - z));
			}
		}
	}

	// ---- items -----------------------------------------------------------------------------------------------

	/**
	 * The special-model argument: the mesh to draw (an item slab), its colors, whether it is a GUI icon, and whether it is
	 * one with screen-anchored stars (the mesh carries the slot grain's star coordinate, {@link VoidedGuiView#itemUv}).
	 */
	public record ItemArgument(float[] mesh, float[] colors, boolean gui, boolean guiScreen) {
	}

	/** Draws an item's Voided layer in item model space, after the layer's item and local transforms. */
	public static final SpecialModelRenderer<ItemArgument> ITEM_RENDERER = new SpecialModelRenderer<>() {
		@Override
		public void submit(ItemArgument argument, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay,
			boolean foil, int outlineColor) {
			VoidedRoute route = route(argument.gui() || RenderSystem.getProjectionType() == ProjectionType.ORTHOGRAPHIC);
			if (route == VoidedRoute.NONE || route == VoidedRoute.PROJECTED && !VoidedProjected.available()) {
				return;
			}
			if (route == VoidedRoute.PROJECTED) {
				for (VoidedProjected.Underlay under : VoidedProjected.Underlay.values()) {
					collector.order(under.order).submitCustomGeometry(poseStack, VoidedProjected.underlayType(under, false),
						(pose, consumer) -> VoidedProjected.emitUnderlay(pose, consumer, argument.mesh(), 1f));
				}
				collector.submitCustomGeometry(poseStack, VoidedProjected.colorType(argument.colors(), false),
					(pose, consumer) -> VoidedProjected.emit(pose, consumer, argument.mesh(), 1f, 1f, argument.colors()));
				return;
			}
			collector.submitCustomGeometry(poseStack, VoidedPipeline.item(argument.colors()), (pose, consumer) -> {
				if (argument.guiScreen()) {
					emitGuiItem(pose, consumer, argument.mesh());
				} else {
					emit(pose, consumer, argument.mesh(), 1f, 1f);
				}
			});
		}

		@Override
		public void getExtents(Consumer<Vector3fc> output) {
			output.accept(new Vector3f(0, 0, ITEM_Z_BACK));
			output.accept(new Vector3f(1, 1, ITEM_Z_FRONT));
		}

		@Override
		public ItemArgument extractArgument(ItemStack stack) {
			return null; // never baked from an item model JSON; ItemTrimLayers supplies the argument
		}
	};

	/**
	 * {@link #emit} for a GUI icon (vanilla's item atlas, {@link ScaledGuiItems}, oversized items): posed here, in pixels of
	 * the texture being drawn into, UV = the slot grain's star coordinate ({@link VoidedGuiView#itemUv}).
	 */
	private static void emitGuiItem(PoseStack.Pose pose, VertexConsumer consumer, float[] mesh) {
		Matrix4fc matrix = pose.pose();
		Vector3f p = new Vector3f();
		float[] screen = new float[2];
		for (int i = 0; i < mesh.length; i += 3) {
			matrix.transformPosition(mesh[i], mesh[i + 1], mesh[i + 2], p);
			VertexConsumer vertex = consumer.addVertex(p.x, p.y, p.z);
			// Relative to the icon's origin: vanilla reallocates animated icons' atlas slots each frame, and the slot moved the stars.
			VoidedGuiView.itemUv(p.x - matrix.m30(), p.y - matrix.m31(), screen);
			vertex.setUv(screen[0], screen[1]);
		}
	}

	/**
	 * Appends the Voided layer for {@code baseTexture}'s opaque texels (an armor icon's trim layer or the dust icon). The
	 * render is marked animated (GUI items redraw every frame) and keyed by texture and colors for the GUI item cache.
	 * False (nothing appended) if the pipeline or texture isn't available.
	 */
	public static boolean appendItemLayer(ItemStackRenderState state, Identifier baseTexture, TrimPalette palette,
		StyleEffect.EndPortal settings, ModelRenderProperties properties, Matrix4fc localTransform, ItemDisplayContext displayContext) {
		boolean armorAnchor = settings.anchor() == StyleEffect.EndPortal.Anchor.ARMOR;
		// A GUI icon feeds screen-anchored stars the slot grain's coordinate via the anchor UV: vanilla's item atlas grows
		// past 512 px when a screen shows many items (the advancements screen at a large GUI scale), and the screen
		// coordinate spans the whole atlas, so its stars came out magnified; enlarged icons (ScaledGuiItems) likewise.
		boolean gui = displayContext == ItemDisplayContext.GUI || ScaledGuiItems.extracting();
		boolean guiScreen = gui && !armorAnchor;
		Optional<float[]> colors = colors(palette, settings, armorAnchor || guiScreen);
		if (colors.isEmpty() || !routable()) {
			return false;
		}
		float[] mesh = ITEM_MESHES.getOrCreate(baseTexture, id -> mask(id).map(m -> TrimTexelMesh.itemSlab(m, ITEM_Z_BACK, ITEM_Z_FRONT)).orElse(null));
		if (mesh == null) {
			return false;
		}
		state.appendModelIdentityElement(baseTexture);
		state.appendModelIdentityElement(Arrays.hashCode(colors.get()));
		state.setAnimated();
		ItemStackRenderState.LayerRenderState layer = state.newLayer();
		layer.setLocalTransform(localTransform);
		properties.applyToLayer(layer, displayContext);
		layer.setExtents(() -> new Vector3fc[] {new Vector3f(0, 0, ITEM_Z_BACK), new Vector3f(1, 1, ITEM_Z_FRONT)});
		layer.setupSpecialModel(ITEM_RENDERER, new ItemArgument(mesh, colors.get(), gui, guiScreen));
		return true;
	}
}
