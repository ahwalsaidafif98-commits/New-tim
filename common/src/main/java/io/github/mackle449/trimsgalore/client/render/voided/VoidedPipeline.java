package io.github.mackle449.trimsgalore.client.render.voided;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.mixin.RenderTypeAccessor;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.blockentity.AbstractEndPortalRenderer;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;

/**
 * Voided's shader without committing Mojang's: vanilla's {@code rendertype_end_portal} fragment source is read from
 * the client's resources, patched ({@link VoidedShaderPatch}) and compiled into our own pipeline, which is inserted
 * into the game's current {@link PipelineCache}. No mixin: the pipeline is not one of vanilla's static pipelines, so
 * nothing else compiles it; a shader reload replaces the cache, which {@link #ensureCompiled} notices and recompiles.
 * The vertex shader is vanilla's own, by id. Under a shader pack this draws GUI icons and previews only; in the world
 * {@link VoidedProjected} does ({@link VoidedRoute}), sampling stars that {@link #STARS} drew offscreen with the same
 * patched fragment ({@link VoidedStarTargets}). Render thread only.
 */
public final class VoidedPipeline {
	/** Vanilla's shader (vertex and fragment), read at runtime. */
	public static final Identifier VANILLA_SHADER = Identifier.withDefaultNamespace("core/rendertype_end_portal");
	/** Our shader id (vertex and fragment): only {@link Source} knows it, as the patched vanilla sources. */
	public static final Identifier FRAGMENT = TrimsGalore.id("core/voided");
	/** The end portal's 15 star layers (vanilla's {@code pipeline/end_portal}; the gateway uses 16). */
	public static final int PORTAL_LAYERS = 15;

	public static final RenderPipeline PIPELINE = RenderPipeline.builder()
		.withLocation(TrimsGalore.id("pipeline/voided"))
		.withBindGroupLayout(BindGroupLayouts.GLOBALS)
		.withBindGroupLayout(BindGroupLayouts.PROJECTION)
		.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
		.withBindGroupLayout(BindGroupLayouts.FOG)
		.withVertexShader(FRAGMENT)
		.withFragmentShader(FRAGMENT)
		.withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
		.withShaderDefine("PORTAL_LAYERS", PORTAL_LAYERS)
		.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
		.withPrimitiveTopology(PrimitiveTopology.QUADS)
		.withColorTargetState(ColorTargetState.DEFAULT)
		.withDepthStencilState(DepthStencilState.DEFAULT)
		.build();

	/** The offscreen star pass's shader id (vertex: ours; fragment: {@link VoidedShaderPatch#patchOffscreen}). */
	static final Identifier STARS_SHADER = TrimsGalore.id("core/voided_stars");
	/** Sky, stars, color strip and the shader pack's inverse ({@link VoidedShaderPatch#PACK_LUT_SAMPLER}). */
	private static final BindGroupLayout STAR_SAMPLERS = BindGroupLayout.builder()
		.withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER)
		.withUniform("Sampler1", UniformType.COMBINED_IMAGE_SAMPLER)
		.withUniform(VoidedShaderPatch.COLORS_SAMPLER, UniformType.COMBINED_IMAGE_SAMPLER)
		.withUniform(VoidedShaderPatch.PACK_LUT_SAMPLER, UniformType.COMBINED_IMAGE_SAMPLER)
		.build();
	/** The offscreen star pass: one triangle over an RGBA8 target, no depth, no blending, no vertex buffer. */
	static final RenderPipeline STARS = RenderPipeline.builder()
		.withLocation(TrimsGalore.id("pipeline/voided_stars"))
		.withBindGroupLayout(BindGroupLayouts.GLOBALS)
		.withBindGroupLayout(BindGroupLayouts.FOG)
		.withVertexShader(STARS_SHADER)
		.withFragmentShader(STARS_SHADER)
		.withBindGroupLayout(STAR_SAMPLERS)
		.withShaderDefine("PORTAL_LAYERS", PORTAL_LAYERS)
		.withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
		.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
		.build();

	/** Color strips kept before an idle one is reused... */
	private static final int SOFT_COLOR_TEXTURES = 64;
	/** ...the most there ever are (32x1 textures)... */
	private static final int MAX_COLOR_TEXTURES = 1024;
	/** ...and how many ticks a strip must have been unused to be reused below that. */
	private static final int IDLE_TICKS = 20;
	/** Encoded color arrays remembered. */
	private static final int MAX_ENCODED = 1024;

	private static PipelineCache compiledInto;
	private static boolean failed;
	/** The cache {@link #STARS} was last compiled into (lazily, on first shader pack use after each reload). */
	private static PipelineCache starsCompiledInto;
	/** {@link #STARS} compiled into {@link #starsCompiledInto}; null if that failed (the pack path then can't draw). */
	private static CompiledRenderPipeline stars;
	private static float[] vanillaColors;
	/** Strip ids by encoded colors; recycled, so render types stay bounded. */
	private static final LeasePool<ColorsKey> STRIP_IDS = new LeasePool<>(SOFT_COLOR_TEXTURES, MAX_COLOR_TEXTURES, IDLE_TICKS);
	/** Each color array's encoded strip, by identity ({@link VoidedColorMemo} hands out one array per look). */
	private static final Map<float[], ColorsKey> ENCODED = new IdentityHashMap<>();
	/** The strip textures by id, with the time texel each holds now ({@link #syncTime}). */
	private static final Map<Identifier, DynamicTexture> STRIPS = new HashMap<>();
	private static final Map<Identifier, Integer> STRIP_TIME = new HashMap<>();
	private static final Map<Identifier, RenderType> WORN_TYPES = new HashMap<>();
	private static final Map<Identifier, RenderType> ITEM_TYPES = new HashMap<>();

	private VoidedPipeline() {
	}

	/** A strip's texels, hashed once. */
	private static final class ColorsKey {
		private final int[] texels;
		private final int hash;

		private ColorsKey(int[] texels) {
			this.texels = texels;
			this.hash = Arrays.hashCode(texels);
		}

		@Override
		public boolean equals(Object o) {
			return o == this || o instanceof ColorsKey k && hash == k.hash && Arrays.equals(texels, k.texels);
		}

		@Override
		public int hashCode() {
			return hash;
		}
	}

	/**
	 * Compiles the pipeline into the current cache if it isn't there yet (first use, or after a shader reload). False if
	 * the vanilla shader can't be read, patched or compiled; that is logged once per reload and the trim draws unstyled.
	 */
	public static boolean ensureCompiled() {
		// RenderSystem has no getter for the current cache; the setter returns the old one, so swap it out and back.
		PipelineCache current = RenderSystem.setCurrentPipelineCache(null);
		RenderSystem.setCurrentPipelineCache(current);
		if (current == null) {
			return false;
		}
		if (current == compiledInto) {
			return !failed;
		}
		compiledInto = current;
		failed = true;
		ResourceManager resources = Minecraft.getInstance().getResourceManager();
		try (Source source = new Source(resources)) {
			if (source.patched.isEmpty() || source.patchedVertex.isEmpty()) {
				TrimsGalore.LOGGER.error("Voided: vanilla's end portal shader has an unexpected shape; Voided trims draw unstyled");
				return false;
			}
			vanillaColors = VoidedShaderPatch.vanillaColors(source.vanilla).orElseThrow();
			CompiledRenderPipeline compiled = RenderSystem.getDevice()
				.compilePipeline(PIPELINE, source, Util.backgroundExecutor()).join().finishCompile();
			if (compiled == null) {
				TrimsGalore.LOGGER.error("Voided: the patched end portal shader failed to compile; Voided trims draw unstyled");
				return false;
			}
			current.insert(PIPELINE, compiled);
			failed = false;
			return true;
		} catch (IOException | RuntimeException e) {
			TrimsGalore.LOGGER.error("Voided: cannot build the end portal pipeline; Voided trims draw unstyled", e);
			return false;
		}
	}

	/** Compiles {@link #STARS} into {@code cache}; a failure only costs the shader pack route (logged once per reload). */
	private static void compileStars(PipelineCache cache) {
		try (Source source = new Source(Minecraft.getInstance().getResourceManager())) {
			if (source.patchedOffscreen.isEmpty()) {
				TrimsGalore.LOGGER.error("Voided: cannot build the offscreen star shader; Voided trims draw unstyled under shader packs");
				return;
			}
			CompiledRenderPipeline compiled = RenderSystem.getDevice()
				.compilePipeline(STARS, source, Util.backgroundExecutor()).join().finishCompile();
			if (compiled == null) {
				TrimsGalore.LOGGER.error("Voided: the offscreen star shader failed to compile; Voided trims draw unstyled under shader packs");
				return;
			}
			cache.insert(STARS, compiled);
			stars = compiled;
		} catch (IOException | RuntimeException e) {
			TrimsGalore.LOGGER.error("Voided: cannot build the offscreen star pipeline; Voided trims draw unstyled under shader packs", e);
		}
	}

	/**
	 * The compiled offscreen star pipeline (held, so the draw never goes through a pipeline lookup a shader pack could
	 * redirect), compiling if needed; empty if it can't be built. Only the shader pack route asks, so players without a
	 * pack never compile it; a shader reload replaces the cache and the next ask recompiles.
	 */
	static Optional<CompiledRenderPipeline> stars() {
		if (!ensureCompiled()) {
			return Optional.empty();
		}
		if (starsCompiledInto != compiledInto) {
			starsCompiledInto = compiledInto;
			stars = null;
			compileStars(compiledInto);
		}
		return Optional.ofNullable(stars);
	}

	/** Vanilla's 16 layer colors as read from its shader (48 floats); empty before the first successful compile. */
	public static Optional<float[]> vanillaColors() {
		return Optional.ofNullable(vanillaColors);
	}

	/**
	 * Worn layering: armor and its trim draw with vanilla's view-offset layering at strength 1 (view space scaled toward
	 * the camera by 1/4096); Voided's mesh replaces the trim at strength 2, so it wins the depth test against the armor
	 * without a normal offset (which would widen it at silhouette edges). Screen positions are unchanged by the scaling.
	 */
	public static final LayeringTransform WORN_LAYERING = new LayeringTransform("trimsgalore_voided_layering",
		matrix -> RenderSystem.getProjectionType().applyLayeringTransform(matrix, 2f));

	/** The worn render type drawing with {@code colors} (48 floats). */
	public static RenderType worn(float[] colors) {
		return WORN_TYPES.computeIfAbsent(colorTexture(colors), id -> create("trimsgalore_voided_worn", id, WORN_LAYERING));
	}

	/**
	 * The item render type drawing with {@code colors} (48 floats): view-offset layering at strength 1 lifts it off the
	 * coplanar item layer below.
	 */
	public static RenderType item(float[] colors) {
		return ITEM_TYPES.computeIfAbsent(colorTexture(colors), id -> create("trimsgalore_voided_item", id, LayeringTransform.VIEW_OFFSET_Z_LAYERING));
	}

	private static RenderType create(String name, Identifier colors, LayeringTransform layering) {
		return RenderTypeAccessor.trimsgalore$create(name, RenderSetup.builder(PIPELINE)
			.withTexture("Sampler0", AbstractEndPortalRenderer.END_SKY_LOCATION)
			.withTexture("Sampler1", AbstractEndPortalRenderer.END_PORTAL_LOCATION)
			.withTexture(VoidedShaderPatch.COLORS_SAMPLER, colors)
			.setLayeringTransform(layering)
			.setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
			.createRenderSetup());
	}

	/** The color strip for {@code colors} (48+ floats), with the pause offset current (for the offscreen star pass). */
	static Identifier strip(float[] colors) {
		return colorTexture(colors);
	}

	private static Identifier colorTexture(float[] colors) {
		ColorsKey key = ENCODED.get(colors);
		if (key == null) {
			if (ENCODED.size() >= MAX_ENCODED) {
				ENCODED.clear();
			}
			key = new ColorsKey(VoidedColors.encode(colors));
			ENCODED.put(colors, key);
		}
		int time = VoidedColors.timeTexel(StyleRenderer.pauseOffset());
		LeasePool.Lease lease = STRIP_IDS.lease(key);
		Identifier id = TrimsGalore.id("voided_colors/" + lease.id());
		if (!lease.write()) {
			syncTime(id, time);
			return id;
		}
		// A new id, or one idle long enough to take over: its texture is rewritten in place (never closed, since render
		// types name the id).
		DynamicTexture texture = STRIPS.get(id);
		boolean reused = texture != null && texture.getPixels() != null;
		NativeImage image = reused ? texture.getPixels() : new NativeImage(VoidedColors.STRIP_TEXELS, 1, false);
		for (int x = 0; x < VoidedColors.STRIP_TEXELS; x++) {
			image.setPixel(x, 0, key.texels[x]);
		}
		image.setPixel(VoidedColors.TIME_TEXEL, 0, time);
		if (reused) {
			texture.upload();
		} else {
			texture = new DynamicTexture(id::toString, image);
			Minecraft.getInstance().getTextureManager().register(id, texture);
			STRIPS.put(id, texture);
		}
		STRIP_TIME.put(id, time);
		return id;
	}

	/** End of a client tick: ages the color strips and the projected route's textures ({@link LeasePool}). */
	public static void endTick() {
		STRIP_IDS.tick();
		VoidedProjected.endTick();
	}

	/**
	 * Vanilla's {@code GameTime} uniform freezes while a singleplayer pause screen is open (the advancements screen), so
	 * the strip carries the style clock's lead over it ({@link VoidedColors#timeTexel}). The texel is rewritten and the
	 * strip re-uploaded only when that changes: every frame while paused, never otherwise.
	 */
	private static void syncTime(Identifier id, int time) {
		Integer held = STRIP_TIME.get(id);
		DynamicTexture texture = STRIPS.get(id);
		if (texture == null || texture.getPixels() == null || (held != null && held == time)) {
			return;
		}
		texture.getPixels().setPixel(VoidedColors.TIME_TEXEL, 0, time);
		texture.upload();
		STRIP_TIME.put(id, time);
	}

	/** Our shader plus vanilla's, from resources; our fragment is the patched vanilla source. */
	private static final class Source implements ShaderSource {
		private final ResourceManager resources;
		private final Map<Identifier, CachedIncludeSource> includes;
		final String vanilla;
		final Optional<String> patched;
		final Optional<String> patchedVertex;
		final Optional<String> patchedOffscreen;

		Source(ResourceManager resources) throws IOException {
			this.resources = resources;
			this.vanilla = read(VANILLA_SHADER, ShaderType.FRAGMENT);
			this.patched = VoidedShaderPatch.patch(vanilla);
			this.patchedVertex = VoidedShaderPatch.patchVertex(read(VANILLA_SHADER, ShaderType.VERTEX));
			this.patchedOffscreen = patched.flatMap(VoidedShaderPatch::patchOffscreen);
			this.includes = ShaderManager.listAllIncludes(resources);
		}

		private String read(Identifier id, ShaderType type) throws IOException {
			try (InputStream in = resources.getResourceOrThrow(type.idConverter().idToFile(id)).open()) {
				return new String(in.readAllBytes(), StandardCharsets.UTF_8);
			}
		}

		@Override
		public String getShader(Identifier id, ShaderType type) {
			if (id.equals(FRAGMENT) && type == ShaderType.FRAGMENT) {
				return patched.orElse(null);
			}
			if (id.equals(FRAGMENT) && type == ShaderType.VERTEX) {
				return patchedVertex.orElse(null);
			}
			if (id.equals(STARS_SHADER)) {
				return type == ShaderType.FRAGMENT ? patchedOffscreen.orElse(null) : VoidedShaderPatch.offscreenVertex();
			}
			try {
				return read(id, type);
			} catch (IOException e) {
				return null;
			}
		}

		@Override
		public CachedIncludeSource getInclude(Identifier id) {
			return includes.get(id);
		}

		@Override
		public void close() {
			includes.values().forEach(CachedIncludeSource::close);
		}
	}
}
