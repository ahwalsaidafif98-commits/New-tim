package io.github.mackle449.trimsgalore.client.render;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.platform.Services;
import java.lang.reflect.Method;
import net.minecraft.util.Util;

/**
 * The only door to Iris, without depending on it: its public v0 API ({@code IrisApi.getInstance()}) is looked up by
 * reflection once. Everything answers "no Iris" when Iris is absent or the API can't be reached.
 *
 * <p>Who asks: Voided draws a flat portal mesh in the world under a shader pack (Iris replaces mod core shaders
 * there), and the lit parts of worn trims add an emissive pass ({@link ShaderGlow}); both hand their pipeline to the
 * pack here.
 *
 * <p>{@link #shaderPackInUse} is cached for {@link #RECHECK_NANOS} (about a frame): renderers ask per piece and per
 * item every frame, and a reflective call each time added up with several Voided wearers in view. A pack change reloads
 * shaders anyway, so a few milliseconds of lag never shows. Render thread only.
 */
public final class IrisCompat {
	/** Iris, as renderers care: not there, there without a shader pack, or drawing with one. */
	public enum State {
		ABSENT, NO_PACK, PACK
	}

	/** How long an answer is reused (5 ms: at most a frame at 200 fps). */
	static final long RECHECK_NANOS = 5_000_000L;

	private static Class<?> type;
	private static Object api;
	private static Method inUse;
	private static Method shadowPass;
	private static boolean resolved;
	private static boolean cached;
	private static long checkedAt;
	private static boolean everChecked;

	private IrisCompat() {
	}

	private static void resolve() {
		if (resolved) {
			return;
		}
		resolved = true;
		if (Services.PLATFORM.isModLoaded("iris")) {
			try {
				type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
				api = type.getMethod("getInstance").invoke(null);
				inUse = type.getMethod("isShaderPackInUse");
				shadowPass = type.getMethod("isRenderingShadowPass");
			} catch (ReflectiveOperationException | RuntimeException e) {
				TrimsGalore.LOGGER.warn("Iris is loaded but its API is unreachable; assuming no shader pack", e);
				inUse = null;
			}
		}
	}

	public static State state() {
		boolean pack = shaderPackInUse();
		return inUse == null ? State.ABSENT : pack ? State.PACK : State.NO_PACK;
	}

	public static boolean shaderPackInUse() {
		resolve();
		if (inUse == null) {
			return false;
		}
		long now = Util.getNanos();
		if (everChecked && now - checkedAt < RECHECK_NANOS) {
			return cached;
		}
		everChecked = true;
		checkedAt = now;
		try {
			cached = (boolean) inUse.invoke(api);
		} catch (ReflectiveOperationException | RuntimeException e) {
			cached = false;
		}
		return cached;
	}

	/** Whether Iris is drawing its shadow map now (never cached: it flips within a frame). */
	public static boolean renderingShadowPass() {
		resolve();
		if (inUse == null) {
			return false;
		}
		try {
			return (boolean) shadowPass.invoke(api);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return false;
		}
	}

	/**
	 * Tells Iris to draw {@code pipeline} with the pack's emissive entity program ({@code gbuffers_spidereyes}), and with
	 * its entity program in the shadow pass ({@code assignPipeline} / {@code assignPipelineShadow}). Iris refuses a second
	 * assignment, so call once per pipeline. False (logged) if Iris is absent or refuses.
	 */
	public static boolean assignEmissiveEntities(RenderPipeline pipeline) {
		resolve();
		if (inUse == null) {
			return false;
		}
		try {
			assign("assignPipeline", "net.irisshaders.iris.api.v0.IrisProgram", "EMISSIVE_ENTITIES", pipeline);
			assign("assignPipelineShadow", "net.irisshaders.iris.api.v0.IrisShadowProgram", "SHADOW_ENTITIES", pipeline);
			return true;
		} catch (ReflectiveOperationException | RuntimeException e) {
			TrimsGalore.LOGGER.warn("Iris would not take {}; what it draws is left out under shader packs", pipeline, e);
			return false;
		}
	}

	/**
	 * Tells Iris to draw {@code pipeline} with the pack's {@code program} (an {@code IrisProgram} name), outside the
	 * shadow pass; once per pipeline. False (logged) if Iris is absent or refuses.
	 */
	public static boolean assignMain(RenderPipeline pipeline, String program) {
		resolve();
		if (inUse == null) {
			return false;
		}
		try {
			assign("assignPipeline", "net.irisshaders.iris.api.v0.IrisProgram", program, pipeline);
			return true;
		} catch (ReflectiveOperationException | RuntimeException e) {
			TrimsGalore.LOGGER.warn("Iris would not take {}; what it draws is left out under shader packs", pipeline, e);
			return false;
		}
	}

	private static void assign(String method, String programType, String program, RenderPipeline pipeline)
		throws ReflectiveOperationException {
		Class<?> programs = Class.forName(programType);
		Object value = null;
		for (Object constant : programs.getEnumConstants()) {
			if (((Enum<?>) constant).name().equals(program)) {
				value = constant;
			}
		}
		if (value == null) {
			throw new NoSuchFieldException(programType + "." + program);
		}
		type.getMethod(method, RenderPipeline.class, programs).invoke(api, pipeline, value);
	}
}
