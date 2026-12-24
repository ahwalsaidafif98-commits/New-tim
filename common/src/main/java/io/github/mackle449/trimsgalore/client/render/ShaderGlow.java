package io.github.mackle449.trimsgalore.client.render;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.mixin.RenderTypeAccessor;
import io.github.mackle449.trimsgalore.trim.ResolvedTrim;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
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
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Glow under a shader pack. Packs light entities themselves, so a full-bright lightmap barely blooms (Complementary
 * even caps entity block light). While a pack is in use, the lit parts of a worn trim are drawn a second time,
 * additively, through the pack's {@code gbuffers_spidereyes} program, so those pixels get brighter and the pack's bloom
 * turns that into a halo. Which parts ({@link #pass}): a glowing trim's whole texture; else Gateway (any
 * animated_texture style) its whole texture, scaled by its light; Magmatic its whole trim, eased up to full on its hot spots
 * ({@link CustomTrimTextureCache.LavaGlowKey}); Twinkling its sparkle frame; Echoing its spreading blooms. A trim takes
 * one of these, never glow's pass and a style's. Voided blooms through its own route.
 *
 * <p>Vanilla's own {@code eyes} type can't do this: it blends translucently, and Complementary writes the eyes program
 * unlit and darkened, so it would replace the trim with a dimmer one. Hence our pipeline: vanilla's eyes pipeline with
 * additive blending (source scaled by alpha, so texture alpha masks and fades the pass and the vertex alpha, the
 * strength, sets how much is added; Iris blends that program the same way), handed to Iris
 * ({@link IrisCompat#assignEmissiveEntities}).
 *
 * <p>Without a pack in use nothing here draws or builds a texture: additive blending would change the vanilla look.
 * Render thread only.
 */
public final class ShaderGlow {
	/** How much of the trim's own color a glowing trim's pass adds, 0..1: the base strength. */
	public static final float STRENGTH = 0.7f;
	/** Twinkling: how much of the sparkle's color is added where it sparkles. */
	public static final float TWINKLING_STRENGTH = STRENGTH;
	/** Magmatic: how much of the frame's color is added on its hot spots (cold pixels get {@code LavaShading.COLD_GLOW} of it). */
	public static final float MAGMATIC_STRENGTH = STRENGTH;
	/** Echoing: how much of the bloom color is added at full bloom. */
	public static final float ECHOING_STRENGTH = STRENGTH;

	/** What of a worn trim the pass covers. */
	public enum Part {
		NONE, TRIM, SPARKLES, HOT_SPOTS, BLOOMS
	}

	/** The pass a worn trim takes: what it covers and how strongly (0..1). */
	public record Pass(Part part, float strength) {
		public static final Pass NONE = new Pass(Part.NONE, 0f);
	}

	private static volatile Float strengthOverride;
	private static final long[] submitted = new long[Part.values().length];

	private ShaderGlow() {
	}

	/** Gateway's strength: glow's, scaled by the light it draws with (standard 11 of 15). */
	public static float lightStrength(int light) {
		return STRENGTH * Math.clamp(light, 0, StyleRenderer.MAX_LIGHT) / StyleRenderer.MAX_LIGHT;
	}

	/**
	 * The pass of a trim with the effective style effect {@code effect} (empty = unstyled) and glow flag, supposing a
	 * pack draws it. Glow covers the whole trim whatever the style, so no style adds to it.
	 */
	static Pass pass(Optional<StyleEffect> effect, boolean glow) {
		if (glow) {
			return new Pass(Part.TRIM, STRENGTH);
		}
		return effect.map(e -> switch (e) {
			// Sparkles set to take world light (glow off) are not meant to shine.
			case StyleEffect.Twinkling twinkling -> twinkling.glow() ? new Pass(Part.SPARKLES, TWINKLING_STRENGTH) : Pass.NONE;
			case StyleEffect.AnimatedTexture texture -> texture.light() > 0
				? new Pass(Part.TRIM, lightStrength(texture.light())) : Pass.NONE;
			case StyleEffect.Magmatic magmatic -> new Pass(Part.HOT_SPOTS, MAGMATIC_STRENGTH);
			case StyleEffect.Echoing echoing -> new Pass(Part.BLOOMS, ECHOING_STRENGTH);
			case StyleEffect.Pulsing pulsing -> Pass.NONE;
			case StyleEffect.Slime slime -> Pass.NONE;
			case StyleEffect.EndPortal endPortal -> Pass.NONE;
		}).orElse(Pass.NONE);
	}

	/** Whether a worn trim layer that wants a pass gets it. */
	static boolean draws(IrisCompat.State iris, boolean wanted, boolean guiPreview, boolean shadowPass) {
		// GUI entity previews aren't drawn by the pack (no bloom there), and the shadow map needs only the trim itself.
		return wanted && iris == IrisCompat.State.PACK && !guiPreview && !shadowPass;
	}

	/**
	 * The pass to draw for this worn trim now: {@link Pass#NONE} without a pack, in a GUI preview or the shadow pass, or
	 * if Iris refused the pipeline. Ask before building a mask, so nothing is built that won't draw.
	 */
	public static Pass passNow(ResolvedTrim trim) {
		IrisCompat.State iris = IrisCompat.state();
		if (iris != IrisCompat.State.PACK) {
			return Pass.NONE;
		}
		Pass pass = pass(StyleSettings.effect(trim), trim.glow());
		boolean gui = RenderSystem.getProjectionType() == ProjectionType.ORTHOGRAPHIC;
		if (!draws(iris, pass.part() != Part.NONE, gui, IrisCompat.renderingShadowPass())) {
			return Pass.NONE;
		}
		Float override = strengthOverride;
		float strength = override == null ? pass.strength() : pass.strength() * override / STRENGTH;
		return strength > 0f && Pipeline.ASSIGNED ? new Pass(pass.part(), Math.min(strength, 1f)) : Pass.NONE;
	}

	/**
	 * Submits the passes that draw from the trim's own texture or a mask of it (glow, Gateway, Magmatic), after the trim's
	 * own submit and with the same model, state and pose; {@code texture} and {@code uvMapping} are the trim layer's.
	 * Twinkling and Echoing submit theirs beside their overlay. Does nothing unless {@link #passNow} says so.
	 */
	public static void submitTrim(OrderedSubmitNodeCollector collector, Model<?> model, Object state, PoseStack poseStack,
		ResolvedTrim trim, Identifier texture, UvMapping uvMapping, Identifier baseTexture, Optional<Identifier> equipmentAssetId) {
		Pass pass = passNow(trim);
		if (pass.part() == Part.TRIM) {
			submit(pass, collector, model, state, poseStack, texture, uvMapping, 0xFFFFFF);
		} else if (pass.part() == Part.HOT_SPOTS) {
			LavaTrims.animated(trim.palette(), trim.style(), trim.params()).flatMap(effect -> TrimOverlays.palette(trim, equipmentAssetId)
				.flatMap(palette -> LavaTrims.key(baseTexture, palette, LavaTrims.range(effect), effect)))
				.flatMap(key -> CustomTrimTextures.cache().getOrBuild(Minecraft.getInstance().getResourceManager(),
					new CustomTrimTextureCache.LavaGlowKey(key)))
				.ifPresent(mask -> submit(pass, collector, model, state, poseStack, mask.textureLocation(), mask, 0xFFFFFF));
		}
	}

	/** Submits {@code pass} (one {@link #passNow} returned) over {@code texture}, tinted {@code rgb}. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void submit(Pass pass, OrderedSubmitNodeCollector collector, Model model, Object state, PoseStack poseStack,
		Identifier texture, UvMapping uvMapping, int rgb) {
		if (pass.part() == Part.NONE) {
			return;
		}
		submitted[pass.part().ordinal()]++;
		collector.submitModel(model, state, poseStack, Pipeline.type(texture), StyleRenderer.FULL_BRIGHT,
			OverlayTexture.NO_OVERLAY, ARGB.color(Math.round(pass.strength() * 255), rgb), uvMapping, 0);
	}

	/**
	 * Test-only: another base strength, every style's scaling with it (0 = no pass); null = the shipped strengths.
	 */
	public static void overrideStrength(Float strength) {
		strengthOverride = strength;
	}

	/** Test-only: how many passes have been submitted. */
	public static long submitted() {
		long sum = 0;
		for (long count : submitted) {
			sum += count;
		}
		return sum;
	}

	/** Test-only: how many passes covering {@code part} have been submitted. */
	public static long submitted(Part part) {
		return submitted[part.ordinal()];
	}

	/** Built and assigned on first use, so only a game with a shader pack in use ever creates it. */
	private static final class Pipeline {
		private static final RenderPipeline PIPELINE = additive(RenderPipelines.EYES);
		private static final boolean ASSIGNED = IrisCompat.assignEmissiveEntities(PIPELINE);
		/** One type per texture: vanilla's atlas and our bounded pools of runtime textures. */
		private static final Map<Identifier, RenderType> TYPES = new HashMap<>();
		/** Strength 2 (armor, trim and overlays use 1), so the pass never loses the depth test to what it brightens. */
		private static final LayeringTransform LAYERING = new LayeringTransform("trimsgalore_shader_glow_layering",
			matrix -> RenderSystem.getProjectionType().applyLayeringTransform(matrix, 2f));

		static RenderType type(Identifier texture) {
			return TYPES.computeIfAbsent(texture, id -> RenderTypeAccessor.trimsgalore$create("trimsgalore_shader_glow",
				RenderSetup.builder(PIPELINE)
					.withTexture("Sampler0", id)
					.setLayeringTransform(LAYERING)
					.sortOnUpload()
					.createRenderSetup()));
		}

		/** {@code eyes} with its translucent blend swapped for alpha-scaled additive. */
		private static RenderPipeline additive(RenderPipeline eyes) {
			RenderPipeline.Builder builder = RenderPipeline.builder()
				.withLocation(TrimsGalore.id("pipeline/shader_glow"))
				.withVertexShader(eyes.getShaders().get(ShaderType.VERTEX))
				.withFragmentShader(eyes.getShaders().get(ShaderType.FRAGMENT))
				.withVertexBinding(0, eyes.getVertexFormatBinding(0))
				.withPrimitiveTopology(eyes.getPrimitiveTopology())
				.withPolygonMode(eyes.getPolygonMode())
				.withCull(eyes.isCull())
				.withDepthStencilState(eyes.getDepthStencilState())
				.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING));
			eyes.getBindGroupLayouts().forEach(builder::withBindGroupLayout);
			eyes.getShaderDefines().flags().forEach(builder::withShaderDefine);
			return builder.build();
		}
	}
}
