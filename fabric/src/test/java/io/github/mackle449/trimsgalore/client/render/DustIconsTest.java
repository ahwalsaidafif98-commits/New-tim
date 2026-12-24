package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Plain trimming dust (no composition, style or tuned palette) draws grayscale, never vanilla's red redstone. */
class DustIconsTest {
	@Test
	void plainDustIsTheGrayscaleTrimKeyRamp() throws IOException {
		TrimPalette own = TrimPalette.of(1, 2, 3, 4, 5, 6, 7, 8);
		TrimPalette base;
		try (InputStream in = DustIconsTest.class.getResourceAsStream("/assets/minecraft/textures/palettes/trim_base.png")) {
			assertNotNull(in, "vanilla trim_base palette not on the test classpath");
			BufferedImage image = ImageIO.read(in);
			int[] colors = new int[TrimPalette.SIZE];
			for (int i = 0; i < colors.length; i++) {
				colors[i] = image.getRGB(i, 0) | 0xFF000000;
			}
			base = TrimPalette.of(colors);
		}
		TrimPalette read = base;
		assertEquals(own, DustIcons.orGray(Optional.of(own), () -> Optional.of(read)), "a dust's own palette wins");
		assertEquals(base, DustIcons.orGray(Optional.empty(), () -> Optional.of(read)), "plain dust: vanilla's key ramp");
		// Resources not readable: the built-in grays.
		assertEquals(ArmorTrimTextures.GRAY_PALETTE, DustIcons.orGray(Optional.empty(), Optional::empty));
		// Vanilla's key ramp is grayscale, lightest first.
		for (int i = 0; i < TrimPalette.SIZE; i++) {
			int c = base.color(i);
			assertEquals((c >> 16) & 0xFF, c & 0xFF, "shade " + i + " is gray");
			assertEquals((c >> 8) & 0xFF, c & 0xFF, "shade " + i + " is gray");
			if (i > 0) {
				assertTrue((c & 0xFF) <= (base.color(i - 1) & 0xFF), "shade " + i + " not darker");
			}
		}
	}
}
