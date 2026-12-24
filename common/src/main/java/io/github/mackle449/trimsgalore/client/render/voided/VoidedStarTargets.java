package io.github.mackle449.trimsgalore.client.render.voided;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.IrisCompat;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.AbstractEndPortalRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.joml.Vector4f;

/**
 * Voided's stars for the shader pack route, drawn on the GPU by our real shader: once per frame per look in use, a
 * triangle over an offscreen color target with {@link VoidedPipeline#STARS} (the patched end portal fragment: the same
 * color strip, star scale, layer range, speed and pause clock, then the shader pack's inverse,
 * {@link VoidedPackColor#lutAtlas}). {@link VoidedProjected}'s color pass samples the target.
 *
 * <p>Vanilla's star coordinate is the screen position, so a screen look's target is window sized and its texels are the
 * screen's pixels; an armor-anchored look's target covers the anchored coordinate's domain
 * ({@link VoidedProjection#ANCHOR_MIN}, {@link #ANCHOR_SIZE} texels a side).
 *
 * <p>When: at the end of level extraction ({@link #drawPending}), before {@code LevelRenderer.render}, the only window in
 * which Iris swaps programs for pipelines; looks are the ones drawn in the previous frame, and the clock is the previous
 * frame's {@code GameTime} (one frame behind, the same every frame). A target new to a look is cleared to black (the
 * pack adds the color pass, so black shows nothing) until its first pass. With no shader pack in use the targets and
 * the table's texture are released (they come back on the next pack frame); the texture manager closes whatever is
 * left at shutdown. Render thread only.
 */
final class VoidedStarTargets {
	/** The anchored domain's target side, texels ({@link VoidedProjection#ANCHOR_SPAN} units: 512 a unit). */
	static final int ANCHOR_SIZE = 2048;
	/** Targets kept before an idle one is reused, the most there ever are, and the idle ticks before reuse. */
	private static final int SOFT_TARGETS = 4, MAX_TARGETS = 12, IDLE_TICKS = 20;
	private static final int MAX_LOOKS = 1024;
	private static final Identifier LUT = TrimsGalore.id("voided_pack_lut");

	private static final LeasePool<Look> IDS = new LeasePool<>(SOFT_TARGETS, MAX_TARGETS, IDLE_TICKS);
	/** Each color array's look, by identity ({@link VoidedColorMemo} hands out one array per look). */
	private static final Map<float[], Look> LOOKS = new IdentityHashMap<>();
	private static final Map<Integer, Target> TARGETS = new HashMap<>();
	/** Looks drawn since the last pass, by target id (an id taken over within a frame keeps the last look). */
	private static final Map<Integer, Look> PENDING = new LinkedHashMap<>();
	private static CompletableFuture<int[]> lutPixels;
	private static DynamicTexture lut;
	private static boolean lutFailed;
	private static long passes;

	private VoidedStarTargets() {
	}

	/** A full Voided color array (anchor and star scale included: both shape the target), hashed once. */
	private static final class Look {
		private final float[] colors;
		private final int hash;

		private Look(float[] colors) {
			this.colors = colors;
			this.hash = Arrays.hashCode(colors);
		}

		boolean anchored() {
			return colors[VoidedColors.LAYERS * 3 + 1] > 0.5f;
		}

		@Override
		public boolean equals(Object o) {
			return o == this || o instanceof Look k && hash == k.hash && Arrays.equals(colors, k.colors);
		}

		@Override
		public int hashCode() {
			return hash;
		}
	}

	/**
	 * An offscreen color target registered as a texture, so render types can name it; its texture and view follow the
	 * target through resizes.
	 */
	private static final class Target extends AbstractTexture {
		private final TextureTarget target;

		private Target(String label, int width, int height) {
			target = new TextureTarget(label, width, height, GpuFormat.RGBA8_UNORM, null);
			sync();
		}

		/** Resizes (contents undefined until the next pass) if the size differs; true if it did. */
		private boolean fit(int width, int height) {
			if (target.width == width && target.height == height) {
				return false;
			}
			target.resize(width, height);
			sync();
			return true;
		}

		private void sync() {
			texture = target.getColorTexture();
			textureView = target.getColorTextureView();
			sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		}

		private void clear() {
			RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(), new Vector4f(0, 0, 0, 1));
		}

		@Override
		public void close() {
			target.destroyBuffers();
			texture = null;
			textureView = null;
		}
	}

	/**
	 * Whether the route can draw: the offscreen pipeline compiled. Starts building the inverse table in the background
	 * the first time it is asked (stars stay black for the moment it takes).
	 */
	static boolean available() {
		if (lutPixels == null) {
			lutPixels = CompletableFuture.supplyAsync(VoidedPackColor::lutAtlas, Util.backgroundExecutor());
		}
		return !lutFailed && VoidedPipeline.stars().isPresent();
	}

	/** The texture holding {@code colors}'s stars (a full Voided color array), drawn for the next frame. */
	static Identifier texture(float[] colors) {
		Look look = LOOKS.get(colors);
		if (look == null) {
			if (LOOKS.size() >= MAX_LOOKS) {
				LOOKS.clear();
			}
			look = new Look(colors);
			LOOKS.put(colors, look);
		}
		LeasePool.Lease lease = IDS.lease(look);
		Identifier name = TrimsGalore.id("voided_stars/" + lease.id());
		Target target = TARGETS.get(lease.id());
		if (target == null) {
			target = new Target(name.toString(), width(look), height(look));
			Minecraft.getInstance().getTextureManager().register(name, target);
			TARGETS.put(lease.id(), target);
			target.clear();
		} else if (lease.write()) {
			// Another look's stars until the next pass: black instead.
			target.fit(width(look), height(look));
			target.clear();
		}
		PENDING.put(lease.id(), look);
		return name;
	}

	/** A look's target width: the window's, or the anchored domain's (field reads, no allocation: per piece). */
	private static int width(Look look) {
		return look.anchored() ? ANCHOR_SIZE : Math.max(1, Minecraft.getInstance().getWindow().getWidth());
	}

	private static int height(Look look) {
		return look.anchored() ? ANCHOR_SIZE : Math.max(1, Minecraft.getInstance().getWindow().getHeight());
	}

	/** Draws the stars of every look drawn since the last call (end of level extraction, outside the world pass). */
	static void drawPending() {
		// Shaders off (or just switched off): no stars needed, so their GPU memory goes too.
		if (!IrisCompat.shaderPackInUse()) {
			PENDING.clear();
			release();
			return;
		}
		if (PENDING.isEmpty()) {
			return;
		}
		Optional<CompiledRenderPipeline> pipeline = VoidedPipeline.stars();
		DynamicTexture table = lut();
		// Before the first frame's uniforms exist there is nothing to draw with.
		if (pipeline.isEmpty() || table == null || RenderSystem.getGlobalSettingsUniform() == null || RenderSystem.getShaderFog() == null) {
			PENDING.clear();
			return;
		}
		TextureManager textures = Minecraft.getInstance().getTextureManager();
		AbstractTexture sky = textures.getTexture(AbstractEndPortalRenderer.END_SKY_LOCATION);
		AbstractTexture stars = textures.getTexture(AbstractEndPortalRenderer.END_PORTAL_LOCATION);
		GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		for (Map.Entry<Integer, Look> entry : PENDING.entrySet()) {
			Target target = TARGETS.get(entry.getKey());
			Look look = entry.getValue();
			target.fit(width(look), height(look));
			AbstractTexture strip = textures.getTexture(VoidedPipeline.strip(look.colors));
			try (RenderPass pass = encoder.createRenderPass(() -> "Trims Galore Voided stars", target.getTextureView(), Optional.empty())) {
				pass.setPipeline(pipeline.get());
				RenderSystem.bindDefaultUniforms(pass);
				// The sky and star textures with their own samplers, as the real shader's render types bind them.
				pass.setUniform("Sampler0", sky.getTextureView(), sky.getSampler());
				pass.setUniform("Sampler1", stars.getTextureView(), stars.getSampler());
				pass.setUniform(VoidedShaderPatch.COLORS_SAMPLER, strip.getTextureView(), nearest);
				pass.setUniform(VoidedShaderPatch.PACK_LUT_SAMPLER, table.getTextureView(), nearest);
				pass.draw(3, 1, 0, 0);
			}
			passes++;
		}
		PENDING.clear();
	}

	/** The inverse table's texture once built (null before; logged once if building failed). */
	private static DynamicTexture lut() {
		if (lut != null || lutFailed || lutPixels == null || !lutPixels.isDone()) {
			return lut;
		}
		int[] pixels;
		try {
			pixels = lutPixels.join();
		} catch (RuntimeException e) {
			TrimsGalore.LOGGER.error("Voided: cannot build the shader pack color table; Voided trims draw black under shader packs", e);
			lutFailed = true;
			return null;
		}
		NativeImage image = new NativeImage(VoidedPackColor.ATLAS_WIDTH, VoidedPackColor.ATLAS_HEIGHT, false);
		for (int y = 0; y < VoidedPackColor.ATLAS_HEIGHT; y++) {
			for (int x = 0; x < VoidedPackColor.ATLAS_WIDTH; x++) {
				image.setPixel(x, y, pixels[y * VoidedPackColor.ATLAS_WIDTH + x]);
			}
		}
		lut = new DynamicTexture(LUT::toString, image);
		Minecraft.getInstance().getTextureManager().register(LUT, lut);
		return lut;
	}

	/**
	 * Closes and unregisters every target and the table's texture (the table's pixels stay, to upload again). The lease
	 * ids stay: {@link #texture} recreates a missing target, cleared, under its old name, which render types still name.
	 */
	private static void release() {
		if (TARGETS.isEmpty() && lut == null) {
			return;
		}
		TextureManager textures = Minecraft.getInstance().getTextureManager();
		for (Integer id : TARGETS.keySet()) {
			textures.release(TrimsGalore.id("voided_stars/" + id));
		}
		TARGETS.clear();
		if (lut != null) {
			textures.release(LUT);
			lut = null;
		}
	}

	/** End of a client tick: ages the targets ({@link LeasePool}). */
	static void endTick() {
		IDS.tick();
	}

	/** Resource reload: forgets looks (targets stay, since render types name them). */
	static void reload() {
		LOOKS.clear();
		PENDING.clear();
	}

	/** Star passes drawn so far (for the client GameTest). */
	static long passes() {
		return passes;
	}
}
