package io.github.mackle449.trimsgalore.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.station.DesignEditor;
import io.github.mackle449.trimsgalore.client.tuner.TunerPalette;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class GuiMemoryTest {
	private static int[] ramp(int base) {
		int[] c = new int[TunerPalette.SIZE];
		for (int i = 0; i < c.length; i++) {
			c[i] = 0xFF000000 | (base + i * 0x101010);
		}
		return c;
	}

	@Test
	void paletteHistoryRoundTrips() {
		TunerPalette a = new TunerPalette(ramp(0x102030));
		a.select(3);
		a.togglePin(1);
		a.togglePin(5);
		a.adjust("bri", 2);
		a.flip();
		a.undo(-1); // leaves one undo and one redo step
		TunerPalette.Memory m = a.memory();
		a.adjust("hue", 4); // later edits must not leak into the stored copy

		TunerPalette b = new TunerPalette(ramp(0x000000));
		b.restore(m);
		assertArrayEquals(m.colors(), b.colors());
		assertEquals(m.selected(), b.selected());
		assertEquals(4, b.selected()); // flip mirrored 3
		assertEquals(Set.of(2, 6), b.pins()); // flip mirrored 1, 5
		assertTrue(b.canUndo());
		assertTrue(b.canRedo());
		b.undo(1);
		b.undo(-1);
		assertArrayEquals(m.colors(), b.colors());
		b.undo(-1);
		assertFalse(b.canUndo());
	}

	@Test
	void editorRoundTrips() {
		DesignEditor a = new DesignEditor();
		a.setName("Stripes");
		a.paint(1, a.regions().get(0).x(), a.regions().get(0).y(), false);
		a.undo();
		a.redo();
		a.paint(1, a.regions().get(0).x() + 1, a.regions().get(0).y(), false);
		a.undo();
		DesignEditor.Memory m = a.memory();

		DesignEditor b = new DesignEditor();
		b.restore(m);
		assertEquals(a.design(), b.design());
		assertEquals(Optional.of("Stripes"), b.name());
		assertTrue(b.canUndo());
		assertTrue(b.canRedo());
	}

	@Test
	void holderIsClearedAndCopiesItsMaps() {
		TreeMap<String, io.github.mackle449.trimsgalore.trim.StyleParams.Value> v = new TreeMap<>();
		var id = net.minecraft.resources.Identifier.withDefaultNamespace("x");
		java.util.HashMap<net.minecraft.resources.Identifier, TreeMap<String, io.github.mackle449.trimsgalore.trim.StyleParams.Value>> adv = new java.util.HashMap<>();
		adv.put(id, v);
		GuiMemory.rememberTuner(new GuiMemory.Tuner(new TunerPalette(ramp(0x102030)).memory(), Optional.of(id), true, 3, adv, Set.of(id)));
		adv.clear();
		assertEquals(Set.of(id), GuiMemory.tuner().orElseThrow().advanced().keySet());
		GuiMemory.rememberStation(new GuiMemory.Station(new DesignEditor().memory(), "n"));
		assertTrue(GuiMemory.station().isPresent());
		assertFalse(GuiMemory.station().orElseThrow().walk()); // Walk defaults Off
		GuiMemory.rememberStation(new GuiMemory.Station(new DesignEditor().memory(), "n", true, true));
		assertTrue(GuiMemory.station().orElseThrow().walk());
		GuiMemory.clear();
		assertTrue(GuiMemory.tuner().isEmpty());
		assertTrue(GuiMemory.station().isEmpty());
	}
}
