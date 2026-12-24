package io.github.mackle449.trimsgalore.gametest;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.TitleScreen;
import org.slf4j.Logger;

/**
 * The client GameTest entrypoints ({@code fabric.mod.json} lists these fields in run order).
 *
 * <p>Fabric's runner stops the whole run at the first test that throws. Each test is therefore wrapped: a failure is
 * logged with its stack trace and recorded, the client is put back on the title screen (where Fabric expects every
 * test to end), and the next test runs. {@link #REPORT} runs last and fails the run if any test failed, naming each.
 */
public final class ClientGameTestSuite {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final List<String> FAILED = new ArrayList<>();
	private static final List<String> PASSED = new ArrayList<>();

	public static final FabricClientGameTest TRIM_PIXEL_IDENTITY = guard(new TrimPixelIdentityClientGameTest());
	public static final FabricClientGameTest BLEND_TRIM = guard(new BlendTrimClientGameTest());
	public static final FabricClientGameTest DUST_ICON = guard(new DustIconClientGameTest());
	public static final FabricClientGameTest STYLE = guard(new StyleClientGameTest());
	public static final FabricClientGameTest TWINKLING = guard(new TwinklingClientGameTest());
	public static final FabricClientGameTest SPECIAL = guard(new SpecialClientGameTest());
	public static final FabricClientGameTest MAGMATIC = guard(new MagmaticClientGameTest());
	public static final FabricClientGameTest GATEWAY = guard(new GatewayClientGameTest());
	public static final FabricClientGameTest VOIDED = guard(new VoidedClientGameTest());
	public static final FabricClientGameTest ECHOING = guard(new EchoingClientGameTest());
	public static final FabricClientGameTest SLIME = guard(new SlimeClientGameTest());
	public static final FabricClientGameTest DESIGN = guard(new DesignClientGameTest());
	public static final FabricClientGameTest STATION = guard(new StationClientGameTest());
	public static final FabricClientGameTest VANILLA_MATCH = guard(new VanillaMatchClientGameTest());
	public static final FabricClientGameTest JOURNAL = guard(new JournalClientGameTest());
	public static final FabricClientGameTest TUNER_STEP_2B = guard(new TunerStep2bClientGameTest());
	public static final FabricClientGameTest TUNER = guard(new TunerClientGameTest());
	public static final FabricClientGameTest MORTAR = guard(new MortarClientGameTest());
	public static final FabricClientGameTest READABILITY = guard(new ReadabilityClientGameTest());
	public static final FabricClientGameTest REDUCE_EFFECTS = guard(new ReduceEffectsClientGameTest());
	public static final FabricClientGameTest PERF = guard(new PerfClientGameTest());
	public static final FabricClientGameTest GALLERY = guard(new GalleryClientGameTest());

	/** Runs only (with the gallery) under {@code -Pshaders}, which loads Iris and names the shader pack. */
	public static final FabricClientGameTest SHADER_GLOW = guard(new ShaderGlowClientGameTest());

	/** Last entrypoint: lists every result and fails the run if any wrapped test failed. */
	public static final FabricClientGameTest REPORT = context -> {
		LOGGER.info("[ClientGameTests] passed {}: {}", PASSED.size(), PASSED);
		LOGGER.info("[ClientGameTests] failed {}: {}", FAILED.size(), FAILED);
		if (!FAILED.isEmpty()) {
			throw new AssertionError(FAILED.size() + " client GameTest(s) failed (stack traces above): " + String.join(", ", FAILED));
		}
	};

	private ClientGameTestSuite() {
	}

	private static FabricClientGameTest guard(FabricClientGameTest test) {
		String name = test.getClass().getSimpleName();
		// The gallery shots are taken under the shader pack too (the look of the real game screenshots).
		boolean shaderTest = test instanceof ShaderGlowClientGameTest || test instanceof GalleryClientGameTest;
		return context -> {
			// The other tests assume vanilla rendering, and the shader check and gallery need Iris: -Pshaders picks one set.
			if (shaderTest != (System.getProperty(ShaderGlowClientGameTest.PACK_PROPERTY) != null)) {
				return;
			}
			LOGGER.info("[ClientGameTests] START {}", name);
			try {
				test.runTest(context);
				PASSED.add(name);
				LOGGER.info("[ClientGameTests] PASS {}", name);
			} catch (AssertionError | RuntimeException e) {
				FAILED.add(name);
				LOGGER.error("[ClientGameTests] FAIL {}", name, e);
				try {
					backToTitle(context);
				} catch (RuntimeException cleanup) {
					// The client itself is gone (e.g. its window was closed): later tests cannot run, so end the
					// run with this test's own failure rather than the cleanup's.
					e.addSuppressed(cleanup);
					throw e;
				}
			}
		};
	}

	/**
	 * Tests open worlds with try-with-resources, so a throw has already left the world; only a screen opened at the
	 * title screen can remain. A server still running is left for Fabric's own end-of-test check to report.
	 */
	private static void backToTitle(ClientGameTestContext context) {
		boolean strayScreen = context.computeOnClient(
			mc -> mc.level == null && mc.getSingleplayerServer() == null && !(mc.gui.screen() instanceof TitleScreen));
		if (strayScreen) {
			context.setScreen(TitleScreen::new);
		}
	}
}
