package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.render.ShaderGlow.Part;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Which worn trims take the shader-pack pass, over what and how strongly. Without a pack the vanilla path stays as it was. */
class ShaderGlowTest {
	private static boolean draws(IrisCompat.State iris, boolean wanted) {
		return ShaderGlow.draws(iris, wanted, false, false);
	}

	private static ShaderGlow.Pass pass(StyleEffect effect, boolean glow) {
		return ShaderGlow.pass(Optional.ofNullable(effect), glow);
	}

	private static StyleEffect gateway(int light) {
		return new StyleEffect.AnimatedTexture(Identifier.withDefaultNamespace("block/nether_portal"), 1f, light);
	}

	@Test
	void neverWithoutIris() {
		assertEquals(false, draws(IrisCompat.State.ABSENT, true));
		assertEquals(false, draws(IrisCompat.State.ABSENT, false));
	}

	@Test
	void neverWithIrisButNoPack() {
		assertEquals(false, draws(IrisCompat.State.NO_PACK, true));
		assertEquals(false, draws(IrisCompat.State.NO_PACK, false));
	}

	@Test
	void onlyWantedPassesWithAPack() {
		assertTrue(draws(IrisCompat.State.PACK, true));
		assertEquals(false, draws(IrisCompat.State.PACK, false));
	}

	@Test
	void notInGuiPreviewsOrTheShadowPass() {
		assertEquals(false, ShaderGlow.draws(IrisCompat.State.PACK, true, true, false));
		assertEquals(false, ShaderGlow.draws(IrisCompat.State.PACK, true, false, true));
	}

	@Test
	void fourStylesBloomWithoutGlowEachOverItsOwnPart() {
		assertEquals(new ShaderGlow.Pass(Part.SPARKLES, ShaderGlow.TWINKLING_STRENGTH), pass(new StyleEffect.Twinkling(), false));
		assertEquals(new ShaderGlow.Pass(Part.TRIM, ShaderGlow.STRENGTH * 11 / 15), pass(gateway(11), false));
		assertEquals(new ShaderGlow.Pass(Part.BLOOMS, ShaderGlow.ECHOING_STRENGTH), pass(new StyleEffect.Echoing(), false));
		assertEquals(new ShaderGlow.Pass(Part.HOT_SPOTS, ShaderGlow.MAGMATIC_STRENGTH), pass(new StyleEffect.Magmatic(), false));
		assertEquals(ShaderGlow.Pass.NONE, pass(null, false));
		assertEquals(ShaderGlow.Pass.NONE, pass(gateway(0), false), "a gateway that takes no light of its own");
		assertEquals(ShaderGlow.Pass.NONE,
			pass(new StyleEffect.Twinkling(10f, 8, 1f, StyleEffect.Twinkling.Shape.SMOOTH, StyleEffect.Twinkling.Size.HALO,
				StyleEffect.Twinkling.Color.LIGHTEST, 0, false), false), "sparkles lit by the world don't bloom");
	}

	@Test
	void glowKeepsTheWholeTrimPassAndNothingElse() {
		for (StyleEffect effect : new StyleEffect[] {null, new StyleEffect.Twinkling(), gateway(11), new StyleEffect.Echoing(),
			new StyleEffect.Magmatic()}) {
			assertEquals(new ShaderGlow.Pass(Part.TRIM, ShaderGlow.STRENGTH), pass(effect, true), String.valueOf(effect));
		}
	}

	@Test
	void strengthsAreFractions() {
		for (float strength : new float[] {ShaderGlow.STRENGTH, ShaderGlow.TWINKLING_STRENGTH, ShaderGlow.MAGMATIC_STRENGTH,
			ShaderGlow.ECHOING_STRENGTH, ShaderGlow.lightStrength(15)}) {
			assertTrue(strength > 0f && strength <= 1f);
		}
	}
}
