package io.github.mackle449.trimsgalore.client.render.voided;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.textures.FilterMode;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.mixin.RenderTypeAccessor;
import io.github.mackle449.trimsgalore.client.render.IrisCompat;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Voided in the world under a shader pack, where Iris won't run our shader: the same texel mesh in the entity vertex
 * format, textured with the stars our real shader drew offscreen this frame ({@link VoidedStarTargets}, one target per
 * look) at the place that shader would sample (the screen position, or for the armor anchor the piece's own coordinates
 * in the anchored domain; the star scale is the offscreen pass's business).
 *
 * <p>The mesh draws three times, so the pack treats its pixels as a flat void with nothing of the armor left in them.
 * First the {@link Underlay} passes, each nearer than the one before and than the armor (so it also keeps the armor's
 * color and surface data out):
 * <ol>
 *   <li>{@link Underlay#MATERIAL}: the pack's textured program, only for the surface data it writes (Complementary: no
 *   reflections, no ambient occlusion, no temporal blur, no light shafts);</li>
 *   <li>{@link Underlay#CLEAR}: the pack's armor glint program in black, which writes unlit color alone: it replaces the
 *   first pass's lit color with black.</li>
 * </ol>
 * Then the color pass, nearest: vanilla's {@code eyes} handed to Iris as emissive entities, which writes color alone,
 * unlit, the same on every face. Iris always adds that program's color to what is there (its own blend for it, whatever
 * the pipeline says), hence the black underneath.
 * Render thread only.
 */
final class VoidedProjected {
	/**
	 * View-offset layering strengths. Each pass is nearer than the one before so it always wins the depth test against it
	 * (two programs need not agree to the last bit), and all are nearer than the armor or item layer below.
	 */
	private static final LayeringTransform WORN_COLOR_LAYERING = layering("trimsgalore_voided_projected_worn", 3f);
	private static final LayeringTransform ITEM_COLOR_LAYERING = layering("trimsgalore_voided_projected_item", 2f);
	private static final Identifier BLACK_TEXTURE = TrimsGalore.id("voided_black");

	/** A pass under the color pass. All are opaque, so submit order decides which draws first. */
	enum Underlay {
		/** Writes the pack's surface data; submitted before the clear. */
		MATERIAL(-2, "TEXTURED", 2f, 1f),
		/** Writes black over the color; submitted before everything at the usual orders (0 and up). */
		CLEAR(-1, "ARMOR_GLINT", 2.5f, 1.5f);

		/** The submit order. */
		final int order;
		private final String program;
		private final LayeringTransform worn;
		private final LayeringTransform item;

		Underlay(int order, String program, float wornStrength, float itemStrength) {
			this.order = order;
			this.program = program;
			String name = "trimsgalore_voided_" + program.toLowerCase(Locale.ROOT);
			this.worn = layering(name + "_worn", wornStrength);
			this.item = layering(name + "_item", itemStrength);
		}
	}

	/** Color pass render types by star texture and whether it is anchored (an id changes looks; the sampler follows). */
	private record TypeKey(Identifier texture, boolean anchored) {
	}

	private static final Map<TypeKey, RenderType> WORN_TYPES = new HashMap<>();
	private static final Map<TypeKey, RenderType> ITEM_TYPES = new HashMap<>();
	private static final Map<Underlay, RenderType> WORN_UNDERLAYS = new EnumMap<>(Underlay.class);
	private static final Map<Underlay, RenderType> ITEM_UNDERLAYS = new EnumMap<>(Underlay.class);
	private static boolean blackRegistered;

	private VoidedProjected() {
	}

	/** Whether this route can draw: Iris took the pipelines and the offscreen star pass can be built. */
	static boolean available() {
		return Pipeline.ASSIGNED && Under.ASSIGNED && VoidedStarTargets.available();
	}

	/**
	 * The color pass's worn or item render type for {@code colors} (a full Voided color array). Screen stars: the target's
	 * texels are the screen's pixels, so nearest; anchored stars: linear, repeating outside the domain.
	 */
	static RenderType colorType(float[] colors, boolean worn) {
		TypeKey key = new TypeKey(VoidedStarTargets.texture(colors), anchored(colors));
		return (worn ? WORN_TYPES : ITEM_TYPES).computeIfAbsent(key, k -> RenderTypeAccessor.trimsgalore$create(
			worn ? "trimsgalore_voided_projected_worn" : "trimsgalore_voided_projected_item",
			RenderSetup.builder(Pipeline.PIPELINE)
				.withTexture("Sampler0", k.texture(), () -> k.anchored()
					? RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR)
					: RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST))
				.setLayeringTransform(worn ? WORN_COLOR_LAYERING : ITEM_COLOR_LAYERING)
				.setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
				.createRenderSetup()));
	}

	/** An underlay pass's worn or item render type, to submit at its {@link Underlay#order}. */
	static RenderType underlayType(Underlay pass, boolean worn) {
		if (!blackRegistered) {
			NativeImage black = new NativeImage(1, 1, false);
			black.setPixel(0, 0, 0xFF000000);
			DynamicTexture texture = new DynamicTexture(BLACK_TEXTURE::toString, black);
			Minecraft.getInstance().getTextureManager().register(BLACK_TEXTURE, texture);
			blackRegistered = true;
		}
		return (worn ? WORN_UNDERLAYS : ITEM_UNDERLAYS).computeIfAbsent(pass, p -> RenderTypeAccessor.trimsgalore$create(
			"trimsgalore_voided_underlay",
			RenderSetup.builder(p == Underlay.MATERIAL ? Under.MATERIAL : Under.CLEAR)
				.withTexture("Sampler0", BLACK_TEXTURE)
				.setLayeringTransform(worn ? p.worn : p.item)
				.createRenderSetup()));
	}

	private static LayeringTransform layering(String name, float strength) {
		return new LayeringTransform(name + "_layering",
			matrix -> RenderSystem.getProjectionType().applyLayeringTransform(matrix, strength));
	}

	/** Emits a quad mesh for an underlay pass: positions as {@code mesh * scale}, on the black texture. */
	static void emitUnderlay(PoseStack.Pose pose, VertexConsumer consumer, float[] mesh, float scale) {
		Matrix4f matrix = pose.pose();
		for (int i = 0; i < mesh.length; i += 3) {
			consumer.addVertex(matrix, mesh[i] * scale, mesh[i + 1] * scale, mesh[i + 2] * scale).setUv(0.5f, 0.5f);
		}
	}

	private static boolean anchored(float[] colors) {
		return colors[VoidedColors.LAYERS * 3 + 1] > 0.5f;
	}

	/**
	 * Emits a quad mesh for the color pass, in the entity format: positions {@code mesh * scale}, UVs where the star texture
	 * holds that point's stars (the screen position, or with the armor anchor the mesh's own coordinates times
	 * {@code uvScale} in the anchored domain, {@link VoidedProjection}).
	 */
	static void emit(PoseStack.Pose pose, VertexConsumer consumer, float[] mesh, float scale, float uvScale, float[] colors) {
		boolean armor = anchored(colors);
		Minecraft mc = Minecraft.getInstance();
		float aspect = (float) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
		float tanHalfFov = (float) Math.tan(Math.toRadians(mc.options.fov().get()) / 2);
		Matrix4f matrix = pose.pose();
		// While vertices are built the model view stack holds the camera's rotation, in the world and for the hand.
		Matrix4f toView = new Matrix4f(RenderSystem.getModelViewStack()).mul(matrix);
		Vector3f view = new Vector3f();
		float[] uv = new float[2];
		for (int i = 0; i < mesh.length; i += 3) {
			float x = mesh[i] * scale, y = mesh[i + 1] * scale, z = mesh[i + 2] * scale;
			if (armor) {
				VoidedProjection.anchorUv(mesh[i] * uvScale, mesh[i + 1] * uvScale, mesh[i + 2] * uvScale, uv);
			} else {
				toView.transformPosition(x, y, z, view);
				VoidedProjection.screenUv(view.x, view.y, view.z, tanHalfFov, aspect, uv);
			}
			consumer.addVertex(matrix, x, y, z)
				.setColor(-1)
				.setUv(uv[0], uv[1])
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(StyleRenderer.FULL_BRIGHT)
				.setNormal(pose, 0f, 1f, 0f);
		}
	}

	/** End of a client tick: ages the star targets. */
	static void endTick() {
		VoidedStarTargets.endTick();
	}

	/** Resource reload: forgets the looks (targets stay, since render types name them). */
	static void reload() {
		VoidedStarTargets.reload();
	}

	/** How many offscreen star passes have been drawn (for the client GameTest). */
	static long paints() {
		return VoidedStarTargets.passes();
	}

	/** The underlay passes' pipelines: vanilla's position-texture shader (the sun and moon's), opaque, for Iris. */
	private static final class Under {
		private static final RenderPipeline MATERIAL =
			opaque(RenderPipelines.CELESTIAL, TrimsGalore.id("pipeline/voided_material"));
		private static final RenderPipeline CLEAR =
			opaque(RenderPipelines.CELESTIAL, TrimsGalore.id("pipeline/voided_clear"));
		private static final boolean ASSIGNED = IrisCompat.assignMain(MATERIAL, Underlay.MATERIAL.program)
			& IrisCompat.assignMain(CLEAR, Underlay.CLEAR.program);
	}

	/** A vanilla pipeline's shaders and inputs, drawn opaque and writing depth: the mesh replaces the trim. */
	private static RenderPipeline opaque(RenderPipeline from, Identifier location) {
		RenderPipeline.Builder builder = RenderPipeline.builder()
			.withLocation(location)
			.withVertexShader(from.getShaders().get(ShaderType.VERTEX))
			.withFragmentShader(from.getShaders().get(ShaderType.FRAGMENT))
			.withVertexBinding(0, from.getVertexFormatBinding(0))
			.withPrimitiveTopology(from.getPrimitiveTopology())
			.withPolygonMode(from.getPolygonMode())
			.withCull(from.isCull())
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.withColorTargetState(ColorTargetState.DEFAULT);
		from.getBindGroupLayouts().forEach(builder::withBindGroupLayout);
		from.getShaderDefines().flags().forEach(builder::withShaderDefine);
		return builder.build();
	}

	/** Built and assigned on first use, so only a game with a shader pack in use ever creates it. */
	private static final class Pipeline {
		private static final RenderPipeline PIPELINE =
			opaque(RenderPipelines.EYES, TrimsGalore.id("pipeline/voided_projected"));
		private static final boolean ASSIGNED = IrisCompat.assignEmissiveEntities(PIPELINE);
	}
}
