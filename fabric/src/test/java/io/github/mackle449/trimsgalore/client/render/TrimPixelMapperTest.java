package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import io.github.mackle449.trimsgalore.trim.TrimPalette;
import net.minecraft.client.resources.palette.Palette;
import org.junit.jupiter.api.Test;

class TrimPixelMapperTest {
	private static final int[] BASE = {
		0xFF101010, 0xFF202020, 0xFF303030, 0xFF404040, 0xFF505050, 0xFF606060, 0xFF707070, 0xFF808080
	};
	private static final int[] TARGET = {
		0xFFFF0001, 0xFFFF0002, 0xFFFF0003, 0xFFFF0004, 0xFFFF0005, 0xFFFF0006, 0xFFFF0007, 0xFFFF0008
	};

	@Test
	void mapsEachBaseColorToTargetAndLeavesOthersUnchanged() {
		int unmapped = 0xFF123456;
		int transparent = 0x00ABCDEF;
		int[] pixels = {BASE[0], BASE[7], unmapped, transparent, BASE[3], BASE[3]};
		int[] expected = {TARGET[0], TARGET[7], unmapped, transparent, TARGET[3], TARGET[3]};
		int[] out = TrimPixelMapper.mapPixels(pixels,
			TrimPixelMapper.mapping(Palette.of(BASE), TrimPalette.of(TARGET)));
		assertArrayEquals(expected, out);
	}

	@Test
	void everyBaseColorMapsToItsIndexedTargetColor() {
		int[] out = TrimPixelMapper.mapPixels(BASE,
			TrimPixelMapper.mapping(Palette.of(BASE), TrimPalette.of(TARGET)));
		assertArrayEquals(TARGET, out);
	}

	@Test
	void originalPixelsAreNotModified() {
		int[] pixels = {BASE[2]};
		TrimPixelMapper.mapPixels(pixels, TrimPixelMapper.mapping(Palette.of(BASE), TrimPalette.of(TARGET)));
		assertArrayEquals(new int[] {BASE[2]}, pixels);
	}
}
