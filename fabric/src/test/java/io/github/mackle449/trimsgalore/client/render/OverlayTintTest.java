package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import org.junit.jupiter.api.Test;

class OverlayTintTest {
	private static final int REDSTONE_0 = 0xFFE62008;

	private static TrimPalette palette(int lightest) {
		return TrimPalette.of(lightest, 0xFF808080, 0xFF707070, 0xFF606060, 0xFF505050, 0xFF404040, 0xFF303030, 0xFF202020);
	}

	@Test
	void twinklingUsesTheLightestShadeLifted() {
		// Not always index 0: the highest OKLab lightness wins, then lifted halfway to white, opaque.
		TrimPalette odd = TrimPalette.of(0xFF303030, 0xFF404040, 0xFFFFE090, 0xFF505050, 0xFF606060, 0xFF707070, 0xFF808080, 0xFF202020);
		assertEquals(StyleRenderer.liftSparkle(0xFFFFE090), StyleRenderer.overlayTint(new StyleEffect.Twinkling(), odd));
		assertEquals(0xFFFFE090, StyleRenderer.lightestShade(odd));
	}

	@Test
	void tiesTakeTheFirstShade() {
		TrimPalette flat = TrimPalette.of(0xFF808080, 0xFF808080, 0xFF808080, 0xFF808080, 0xFF808080, 0xFF808080, 0xFF808080, 0xFF808080);
		assertEquals(0xFF808080, StyleRenderer.lightestShade(flat));
	}

	@Test
	void otherOverlaysUseIndexZero() {
		assertEquals(REDSTONE_0, StyleRenderer.overlayTint(new StyleEffect.Magmatic(), palette(REDSTONE_0)));
		assertEquals(0xFF123456, StyleRenderer.overlayTint(new StyleEffect.Magmatic(), palette(0x80123456)));
	}
}
