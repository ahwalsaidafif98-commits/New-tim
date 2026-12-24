package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.trim.TrimPalette;
import net.minecraft.client.resources.palette.Palette;
import org.junit.jupiter.api.Test;

class PixelImageTest {
	private static PixelImage image(int w, int h, int... argb) {
		return new PixelImage(w, h, argb);
	}

	@Test
	void identicalRegionsMatch() {
		PixelImage a = image(3, 2, 1, 2, 3, 4, 5, 6);
		assertTrue(PixelImage.compare(a, image(3, 2, 1, 2, 3, 4, 5, 6)).identical());
	}

	@Test
	void reportsCountFirstPixelAndMaxDelta() {
		PixelImage a = image(3, 2, 0xFF000000, 0xFF101010, 0xFF202020, 0xFF303030, 0xFF404040, 0xFF505050);
		PixelImage b = image(3, 2, 0xFF000000, 0xFF101010, 0xFF202020, 0xFF303030, 0xFF404045, 0xFF905050);
		PixelImage.Diff diff = PixelImage.compare(a, b);
		assertEquals(2, diff.mismatches());
		assertEquals(6, diff.total());
		assertEquals(1, diff.firstX());
		assertEquals(1, diff.firstY());
		assertEquals(0xFF404040, diff.expected());
		assertEquals(0xFF404045, diff.actual());
		assertEquals(0x40, diff.maxChannelDelta());
		assertTrue(diff.describe().contains("2/6 pixels differ, first at (1,1) expected #FF404040 actual #FF404045"));
	}

	@Test
	void subRegionsAreComparedAtTheirOwnOffsets() {
		PixelImage atlas = image(4, 2, 9, 9, 7, 8, 9, 9, 5, 6);
		PixelImage ours = image(2, 2, 7, 8, 5, 6);
		assertTrue(PixelImage.compareRegion(atlas, 2, 0, ours, 0, 0, 2, 2).identical());
		assertFalse(PixelImage.compareRegion(atlas, 1, 0, ours, 0, 0, 2, 2).identical());
	}

	@Test
	void invisibleRgbIsIgnoredOnlyWhenRequestedAndOnlyForAlphaZeroOnBothSides() {
		PixelImage a = image(3, 1, 0x00112233, 0x00112233, 0xFF112233);
		PixelImage b = image(3, 1, 0x00000000, 0x01112233, 0xFF112234);
		assertEquals(3, PixelImage.compare(a, b).mismatches());
		PixelImage.Diff diff = PixelImage.compareRegion(a, 0, 0, b, 0, 0, 3, 1, true);
		assertEquals(2, diff.mismatches()); // alpha 0 vs 1, and a visible pixel's blue
		assertEquals(1, diff.ignored());
		assertEquals(1, diff.firstX());
	}

	@Test
	void differentSizesAreAFullMismatch() {
		PixelImage.Diff diff = PixelImage.compare(image(2, 1, 1, 2), image(1, 2, 1, 2));
		assertEquals(2, diff.mismatches());
	}

	@Test
	void outOfBoundsRegionsThrow() {
		PixelImage a = image(2, 2, 1, 2, 3, 4);
		assertThrows(IllegalArgumentException.class, () -> PixelImage.compareRegion(a, 1, 1, a, 0, 0, 2, 2));
		assertThrows(IllegalArgumentException.class, () -> new PixelImage(2, 2, new int[3]));
	}

	@Test
	void abgrToArgbSwapsRedAndBlue() {
		assertEquals(0x80112233, PixelImage.abgrToArgb(0x80332211));
	}

	@Test
	void paletteBecomesTrimPaletteWithExactColors() {
		int[] colors = {0xFF000001, 0xFF000002, 0xFF000003, 0xFF000004, 0xFF000005, 0xFF000006, 0xFF000007, 0xFF000008};
		assertEquals(TrimPalette.of(colors), PixelImage.toTrimPalette(Palette.of(colors)));
		assertThrows(IllegalArgumentException.class, () -> PixelImage.toTrimPalette(Palette.of(1, 2, 3)));
	}
}
