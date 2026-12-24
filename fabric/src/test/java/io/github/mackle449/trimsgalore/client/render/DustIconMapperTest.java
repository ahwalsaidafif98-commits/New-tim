package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DustIconMapperTest {
	private static final TrimPalette PALETTE = TrimPalette.of(new int[] {
		0xFF100000, 0xFF200000, 0xFF300000, 0xFF400000, 0xFF500000, 0xFF600000, 0xFF700000, 0xFF800000});

	private static int gray(int v) {
		return 0xFF000000 | v << 16 | v << 8 | v;
	}

	@Test
	void sevenShadesSpreadOverZeroToSeven() {
		int[] pixels = new int[7];
		for (int i = 0; i < 7; i++) {
			pixels[i] = gray(250 - i * 30); // brightest first
		}
		Map<Integer, Integer> map = DustIconMapper.shadeIndices(pixels);
		int[] expected = {0, 1, 2, 4, 5, 6, 7}; // round(r * 7 / 6)
		for (int i = 0; i < 7; i++) {
			assertEquals(expected[i], map.get(pixels[i] & 0xFFFFFF), "rank " + i);
		}
	}

	@Test
	void rankIgnoresPixelOrderAndBrightestGetsIndexZero() {
		Map<Integer, Integer> map = DustIconMapper.shadeIndices(new int[] {gray(10), gray(200), gray(100)});
		assertEquals(0, map.get(0xC8C8C8));
		assertEquals(4, map.get(0x646464)); // round(1 * 7 / 2)
		assertEquals(7, map.get(0x0A0A0A));
	}

	@Test
	void singleShadeMapsToIndexZero() {
		assertEquals(0, DustIconMapper.shadeIndices(new int[] {gray(77), gray(77)}).get(0x4D4D4D));
	}

	@Test
	void moreThanEightShadesQuantizeIntoEightBins() {
		int[] pixels = new int[12];
		for (int i = 0; i < 12; i++) {
			pixels[i] = gray(240 - i * 20); // 240 .. 20
		}
		Map<Integer, Integer> map = DustIconMapper.shadeIndices(pixels);
		assertEquals(0, map.get(pixels[0] & 0xFFFFFF));
		assertEquals(7, map.get(pixels[11] & 0xFFFFFF));
		int previous = 0;
		for (int pixel : pixels) {
			int index = map.get(pixel & 0xFFFFFF);
			assertEquals(true, index >= previous && index <= 7, "indices never decrease as shades darken");
			previous = index;
		}
		assertEquals(8, map.values().stream().distinct().count(), "all 8 bins used by an even ramp");
	}

	@Test
	void transparencyIsKeptAndNotCountedAsShade() {
		int clear = 0x00ABCDEF;
		int[] out = DustIconMapper.remap(new int[] {clear, gray(200), gray(50)}, PALETTE);
		assertEquals(clear, out[0], "alpha 0 pixel unchanged, RGB included");
		assertEquals(PALETTE.color(0), out[1]);
		assertEquals(PALETTE.color(7), out[2]);
	}

	@Test
	void partialAlphaIsScaledByPaletteAlpha() {
		TrimPalette half = TrimPalette.of(new int[] {0x80FF0000, 0x80FF0000, 0x80FF0000, 0x80FF0000, 0x80FF0000, 0x80FF0000, 0x80FF0000, 0x80FF0000});
		int[] out = DustIconMapper.remap(new int[] {0x80FFFFFF, 0xFFFFFFFF}, half);
		assertEquals(0x40FF0000, out[0]);
		assertEquals(0x80FF0000, out[1]);
	}

	@Test
	void differentPalettesGiveDifferentImagesWithTheSameShape() {
		int[] pixels = {0, gray(240), gray(120), gray(40), 0};
		TrimPalette other = TrimPalette.of(new int[] {0xFF00FF00, 0xFF00EE00, 0xFF00DD00, 0xFF00CC00, 0xFF00BB00, 0xFF00AA00, 0xFF009900, 0xFF008800});
		int[] a = DustIconMapper.remap(pixels, PALETTE);
		int[] b = DustIconMapper.remap(pixels, other);
		assertNotEquals(a[1], b[1]);
		for (int i = 0; i < pixels.length; i++) {
			assertEquals(pixels[i] >>> 24, a[i] >>> 24);
			assertEquals(a[i] >>> 24, b[i] >>> 24);
		}
	}
}
