package io.github.mackle449.trimsgalore.client.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.PieceRegions;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import javax.imageio.ImageIO;
import net.minecraft.world.entity.EquipmentSlot;
import org.junit.jupiter.api.Test;

class DesignEditorTest {
	// Helmet front face is layer 1 at (8,8)-(15,15); chest front is layer 1 (20,20)-(27,31); leggings front is layer 2
	// at the same place; (0,0) is outside every region.
	private static final int HEAD_X = 10;
	private static final int HEAD_Y = 10;

	@Test
	void loadingOntoSomePiecesKeepsTheOthersAndTheName() {
		DesignEditor e = new DesignEditor();
		e.setName("mine");
		e.paint(1, HEAD_X, HEAD_Y, false);
		e.setPiece(EquipmentSlot.CHEST);
		e.paint(1, 20, 20, false);
		// Loaded: another helmet cell, a leggings cell, nothing on the chestplate.
		TrimDesign loaded = new TrimDesign(Optional.of("theirs"), Cells.empty().with(HEAD_X + 1, HEAD_Y, Cells.pinned(2)),
			Cells.empty().with(20, 20, Cells.pinned(3)));

		e.load(loaded, java.util.Set.of(EquipmentSlot.HEAD, EquipmentSlot.LEGS));
		assertEquals(Cells.EMPTY, e.cell(1, HEAD_X, HEAD_Y), "a ticked piece is replaced");
		assertEquals(Cells.pinned(2), e.cell(1, HEAD_X + 1, HEAD_Y));
		assertEquals(Cells.pinned(3), e.cell(2, 20, 20));
		assertEquals(Cells.DRAWN, e.cell(1, 20, 20), "an unticked piece stays");
		assertEquals(Optional.of("mine"), e.name());
		assertTrue(e.undo(), "one step back to the drawing before the load");
		assertEquals(Cells.DRAWN, e.cell(1, HEAD_X, HEAD_Y));
		assertEquals(Cells.EMPTY, e.cell(2, 20, 20));

		e.load(loaded, java.util.Set.of());
		assertEquals(Cells.DRAWN, e.cell(1, HEAD_X, HEAD_Y), "no ticked piece, no change");
		e.load(loaded, java.util.Set.of(DesignEditor.PIECES));
		assertEquals(Optional.of("theirs"), e.name());
		assertEquals(Cells.EMPTY, e.cell(1, 20, 20), "all pieces: the whole design");
	}

	@Test
	void paintDrawsAndEraseClears() {
		DesignEditor e = new DesignEditor();
		assertTrue(e.paint(1, HEAD_X, HEAD_Y, false));
		assertEquals(Cells.DRAWN, e.cell(1, HEAD_X, HEAD_Y));
		assertFalse(e.paint(1, HEAD_X, HEAD_Y, false), "painting the same value again changes nothing");
		assertTrue(e.paint(1, HEAD_X, HEAD_Y, true));
		assertEquals(Cells.EMPTY, e.cell(1, HEAD_X, HEAD_Y));
		assertFalse(e.paint(1, HEAD_X, HEAD_Y, true), "erasing an empty cell changes nothing");
	}

	@Test
	void advancedModePinsTheChosenShadeAndEraseClearsIt() {
		DesignEditor e = new DesignEditor();
		e.setAdvanced(true);
		e.setShade(5);
		assertTrue(e.paint(1, HEAD_X, HEAD_Y, false));
		assertEquals(Cells.pinned(5), e.cell(1, HEAD_X, HEAD_Y));
		e.setShade(0);
		assertTrue(e.paint(1, HEAD_X, HEAD_Y, false), "repainting with another shade re-pins");
		assertEquals(Cells.pinned(0), e.cell(1, HEAD_X, HEAD_Y));
		assertTrue(e.paint(1, HEAD_X, HEAD_Y, true));
		assertEquals(Cells.EMPTY, e.cell(1, HEAD_X, HEAD_Y));
		e.setShade(99);
		assertEquals(7, e.shade());
		e.setShade(-3);
		assertEquals(0, e.shade());
		e.setAdvanced(false);
		e.paint(1, HEAD_X, HEAD_Y, false);
		assertEquals(Cells.DRAWN, e.cell(1, HEAD_X, HEAD_Y), "plain mode draws a generated-shade cell");
	}

	@Test
	void editsOutsideThePiecesRegionsAreIgnored() {
		DesignEditor e = new DesignEditor();
		assertFalse(e.paint(1, 0, 0, false), "(0,0) is in no region");
		assertFalse(e.paint(1, 24, 24, false), "chest front is not a helmet region");
		assertFalse(e.paint(2, HEAD_X, HEAD_Y, false), "the helmet has no layer 2 cells");
		assertFalse(e.paint(1, -1, 3, false));
		assertFalse(e.paint(1, 64, 3, false));
		assertFalse(e.paint(1, 3, 32, false));
		assertTrue(e.layer(1).isEmpty() && e.layer(2).isEmpty());
		assertFalse(e.canUndo(), "ignored edits leave no undo step");

		e.setPiece(EquipmentSlot.LEGS);
		assertTrue(e.paint(2, 24, 24, false), "leggings use layer 2");
		assertFalse(e.paint(1, 24, 24, false), "but not layer 1 at the same place");
		e.setPiece(EquipmentSlot.CHEST);
		assertTrue(e.paint(1, 24, 24, false));
		assertFalse(e.paint(2, 20, 20, false));
		e.setPiece(EquipmentSlot.MAINHAND);
		assertEquals(EquipmentSlot.CHEST, e.piece(), "a non-armor slot is not a piece");
	}

	@Test
	void aStrokeIsOneUndoStep() {
		DesignEditor e = new DesignEditor();
		e.beginStroke();
		e.paint(1, 9, 9, false);
		e.paint(1, 10, 9, false);
		e.paint(1, 11, 9, false);
		e.endStroke();
		assertEquals(1, e.undoDepth());
		assertTrue(e.undo());
		assertTrue(e.layer(1).isEmpty());
		assertTrue(e.redo());
		assertEquals(Cells.DRAWN, e.cell(1, 9, 9));
		assertEquals(Cells.DRAWN, e.cell(1, 11, 9));
		assertFalse(e.canRedo());
	}

	@Test
	void aStrokeThatChangesNothingLeavesNoStep() {
		DesignEditor e = new DesignEditor();
		e.beginStroke();
		e.paint(1, 9, 9, true);
		e.paint(1, 0, 0, false);
		e.endStroke();
		assertFalse(e.canUndo());
	}

	@Test
	void undoRedoBounds() {
		DesignEditor e = new DesignEditor();
		assertFalse(e.undo());
		assertFalse(e.redo());
		e.paint(1, 9, 9, false);
		e.paint(1, 10, 9, false);
		assertTrue(e.undo());
		assertTrue(e.undo());
		assertFalse(e.undo(), "nothing left to undo");
		assertTrue(e.redo());
		assertTrue(e.redo());
		assertFalse(e.redo(), "nothing left to redo");
		assertEquals(Cells.DRAWN, e.cell(1, 10, 9));
		// A new edit after an undo drops the redo history.
		e.undo();
		e.paint(1, 12, 9, false);
		assertFalse(e.canRedo());
		assertEquals(Cells.EMPTY, e.cell(1, 10, 9));
	}

	@Test
	void undoKeepsAtLeast32StepsAndDropsTheOldestBeyondTheLimit() {
		assertTrue(DesignEditor.UNDO_LIMIT >= 32);
		DesignEditor e = new DesignEditor();
		int edits = DesignEditor.UNDO_LIMIT + 10;
		for (int i = 0; i < edits; i++) {
			// Each edit changes one distinct cell of the helmet front (8 x 8) or, once it is full, a pinned shade.
			int x = 8 + i % 8;
			int y = 8 + (i / 8) % 8;
			e.setAdvanced(i >= 64);
			e.setShade(i % 8);
			assertTrue(e.paint(1, x, y, false), "edit " + i);
		}
		assertEquals(DesignEditor.UNDO_LIMIT, e.undoDepth());
		int undone = 0;
		while (e.undo()) {
			undone++;
		}
		assertEquals(DesignEditor.UNDO_LIMIT, undone);
		assertFalse(e.layer(1).isEmpty(), "the oldest steps are gone, so the earliest edits cannot be undone");
	}

	@Test
	void clearPieceOnlyClearsThatPieceAndIsUndoable() {
		DesignEditor e = new DesignEditor();
		e.paint(1, HEAD_X, HEAD_Y, false);
		e.setPiece(EquipmentSlot.CHEST);
		e.paint(1, 24, 24, false);
		e.paint(1, 42, 20, false);
		e.setPiece(EquipmentSlot.LEGS);
		e.paint(2, 24, 24, false);
		assertTrue(e.clearPiece());
		assertEquals(Cells.EMPTY, e.cell(2, 24, 24));
		assertEquals(Cells.DRAWN, e.cell(1, 24, 24), "chest cells stay");
		assertEquals(Cells.DRAWN, e.cell(1, HEAD_X, HEAD_Y), "helmet cells stay");
		assertFalse(e.clearPiece(), "an already clear piece reports no change");
		e.setPiece(EquipmentSlot.CHEST);
		assertTrue(e.clearPiece());
		assertEquals(Cells.EMPTY, e.cell(1, 24, 24));
		assertEquals(Cells.EMPTY, e.cell(1, 42, 20));
		assertEquals(Cells.DRAWN, e.cell(1, HEAD_X, HEAD_Y));
		assertTrue(e.undo());
		assertEquals(Cells.DRAWN, e.cell(1, 24, 24), "clear is one undo step");
		assertEquals(Cells.DRAWN, e.cell(1, 42, 20));
	}

	@Test
	void designReflectsTheDrawingAndNameAndLoadReplacesIt() {
		DesignEditor e = new DesignEditor();
		assertTrue(e.design().validate().isError(), "an empty drawing is not a valid design");
		e.paint(1, HEAD_X, HEAD_Y, false);
		e.setName("  Star ");
		TrimDesign design = e.design();
		assertTrue(design.validate().isSuccess());
		assertEquals(Optional.of("Star"), design.name());
		assertEquals(Cells.DRAWN, design.layer1().get(HEAD_X, HEAD_Y));

		e.setName("   ");
		assertEquals(Optional.empty(), e.name());
		e.setName("x".repeat(TrimDesign.MAX_NAME_LENGTH + 20));
		assertEquals(TrimDesign.MAX_NAME_LENGTH, e.name().orElseThrow().length());
		assertTrue(e.design().validate().isSuccess(), "an over-long name is cut, so the design stays valid");

		DesignEditor other = new DesignEditor();
		other.load(design);
		assertEquals(design, other.design());
		assertFalse(other.canUndo(), "loading over an empty drawing records nothing");
	}

	@Test
	void loadKeepsThePreviousDrawingAsOneUndoStep() {
		DesignEditor e = new DesignEditor();
		e.paint(1, HEAD_X, HEAD_Y, false);
		e.paint(1, HEAD_X + 1, HEAD_Y, false);
		e.setName("Old");
		DesignEditor source = new DesignEditor();
		source.paint(1, HEAD_X + 2, HEAD_Y, false);
		TrimDesign other = source.design();
		e.load(other);
		assertEquals(other.layer1(), e.layer(1));
		assertTrue(e.canUndo());
		assertEquals(3, e.undoDepth(), "two strokes plus the load");
		assertTrue(e.undo());
		assertEquals(Cells.DRAWN, e.cell(1, HEAD_X, HEAD_Y), "undo brings the old drawing back");
		assertEquals(Cells.DRAWN, e.cell(1, HEAD_X + 1, HEAD_Y));
		assertEquals(Cells.EMPTY, e.cell(1, HEAD_X + 2, HEAD_Y));
		assertTrue(e.redo());
		assertEquals(other.layer1(), e.layer(1));
		e.load(other);
		assertEquals(3, e.undoDepth(), "loading the same drawing again records nothing");
	}

	@Test
	void versionChangesOnEveryEditOnly() {
		DesignEditor e = new DesignEditor();
		int v = e.version();
		e.paint(1, 0, 0, false);
		assertEquals(v, e.version(), "an ignored edit is not a change");
		e.paint(1, HEAD_X, HEAD_Y, false);
		assertTrue(e.version() != v);
		v = e.version();
		e.undo();
		assertTrue(e.version() != v);
	}

	/** Cells no armor's texture covers (once blocked in the editor) are drawn like any other: renders are unclipped. */
	@Test
	void aCellNoArmorCoversCanBeDrawn() throws IOException {
		DesignEditor editor = new DesignEditor();
		int uncovered = 0;
		for (EquipmentSlot piece : DesignEditor.PIECES) {
			editor.setPiece(piece);
			for (PieceRegions.Region r : editor.regions()) {
				boolean[] covered = coveredByAnyArmor(r.layer());
				for (int y = r.y(); y < r.y() + r.h(); y++) {
					for (int x = r.x(); x < r.x() + r.w(); x++) {
						if (!covered[y * Cells.WIDTH + x]) {
							assertTrue(editor.paint(r.layer(), x, y, false), piece + " " + x + "," + y);
							assertEquals(Cells.DRAWN, editor.cell(r.layer(), x, y));
							uncovered++;
						}
					}
				}
			}
		}
		assertTrue(uncovered > 0, "the armor textures leave some piece cells open");
	}

	@Test
	void theTurtleShellIsOfferedForTheHelmetOnly() {
		assertFalse(DesignEditor.armorOk("turtle", EquipmentSlot.CHEST));
		assertTrue(DesignEditor.armorOk("turtle", EquipmentSlot.HEAD));
		assertTrue(DesignEditor.armorOk("iron", EquipmentSlot.FEET));
	}

	/** The sheet cells of a layer that some armor's own texture (client jar) has an opaque pixel in. */
	private static boolean[] coveredByAnyArmor(int layer) throws IOException {
		boolean[] out = new boolean[Cells.COUNT];
		String folder = layer == 2 ? "humanoid_leggings/" : "humanoid/";
		for (String armor : DesignEditor.ARMORS) {
			String name = "turtle".equals(armor) ? "turtle_scute" : armor;
			for (String texture : "leather".equals(armor) ? new String[] {name, "leather_overlay"} : new String[] {name}) {
				try (InputStream in = DesignEditorTest.class
					.getResourceAsStream("/assets/minecraft/textures/entity/equipment/" + folder + texture + ".png")) {
					if (in == null) {
						continue; // the turtle has no leggings sheet
					}
					BufferedImage image = ImageIO.read(in);
					for (int i = 0; i < out.length; i++) {
						out[i] |= image.getRGB(i % Cells.WIDTH, i / Cells.WIDTH) >>> 24 != 0;
					}
				}
			}
		}
		return out;
	}
}
