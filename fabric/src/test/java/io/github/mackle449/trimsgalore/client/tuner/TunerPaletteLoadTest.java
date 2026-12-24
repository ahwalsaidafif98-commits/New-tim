package io.github.mackle449.trimsgalore.client.tuner;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Set;
import org.junit.jupiter.api.Test;

class TunerPaletteLoadTest {
	private static int[] ramp(int base) {
		int[] c = new int[TunerPalette.SIZE];
		for (int i = 0; i < c.length; i++) {
			c[i] = 0xFF000000 | (base + i * 0x101010);
		}
		return c;
	}

	@Test
	void loadWithNoPinsReplacesEverythingInOneUndoStep() {
		int[] before = ramp(0x102030);
		TunerPalette p = new TunerPalette(before);
		p.load(ramp(0x400000));
		assertArrayEquals(ramp(0x400000), p.colors());
		p.undo(-1);
		assertArrayEquals(before, p.colors());
		assertFalse(p.canUndo());
	}

	@Test
	void loadKeepsPinnedShadesAndSelection() {
		int[] before = ramp(0x102030);
		TunerPalette p = new TunerPalette(before);
		p.togglePin(0);
		p.togglePin(7);
		p.select(3);
		int[] loaded = ramp(0x400000);
		p.load(loaded);
		int[] now = p.colors();
		for (int i = 0; i < TunerPalette.SIZE; i++) {
			assertEquals(i == 0 || i == 7 ? before[i] : loaded[i], now[i], "shade " + i);
		}
		assertEquals(Set.of(0, 7), p.pins());
		assertEquals(3, p.selected());
		p.undo(-1);
		assertArrayEquals(before, p.colors());
		assertEquals(Set.of(0, 7), p.pins());
	}
}
