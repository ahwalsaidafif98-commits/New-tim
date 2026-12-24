package io.github.mackle449.trimsgalore.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ViewerLayoutTest {
	@Test
	void roomForBothCentersThePair() {
		// 320 + 2 + 156 = 478 wide: on a 600 screen the pair starts at 61 and the panel sits 2 right of the GUI
		int left = ViewerLayout.guiLeft(600, 320, 140, true);
		assertEquals(61, left);
		int panel = ViewerLayout.panelX(600, left, 320);
		assertEquals(left + 320 + ViewerLayout.GAP, panel);
		assertFalse(ViewerLayout.overlays(panel, left, 320));
	}

	@Test
	void closedPanelKeepsTheGuiWhereItIs() {
		assertEquals(140, ViewerLayout.guiLeft(600, 320, 140, false));
	}

	@Test
	void tooNarrowOverlaysAgainstTheRightEdge() {
		int left = ViewerLayout.guiLeft(400, 320, 40, true);
		assertEquals(40, left);
		int panel = ViewerLayout.panelX(400, left, 320);
		assertEquals(400 - ViewerLayout.MIN_W, panel);
		assertTrue(ViewerLayout.overlays(panel, left, 320));
		assertEquals(0, ViewerLayout.panelX(100, 0, 320));
	}

	@Test
	void exactFitIsBeside() {
		assertEquals(0, ViewerLayout.guiLeft(478, 320, 79, true));
		assertFalse(ViewerLayout.overlays(ViewerLayout.panelX(478, 0, 320), 0, 320));
	}

	@Test
	void hitBoxes() {
		assertTrue(ViewerLayout.inPanel(500, 10, 500, 156, 10, 240));
		assertFalse(ViewerLayout.inPanel(656, 10, 500, 156, 10, 240));
		assertTrue(ViewerLayout.inView(504, 16, 500, 156, 10));
		assertFalse(ViewerLayout.inView(503, 16, 500, 156, 10));
		assertFalse(ViewerLayout.inView(504, 16 + ViewerLayout.VIEW_H, 500, 156, 10));
	}

	@Test
	void toggleIsTheSameTopRightSpotOnEveryGui() {
		// station 304 wide, tuner 320 wide: 8 from the right edge, 80x12, on the top row
		assertEquals(216, ViewerLayout.toggleX(304));
		assertEquals(232, ViewerLayout.toggleX(320));
		assertEquals(304 - ViewerLayout.TOGGLE_INSET, ViewerLayout.toggleX(304) + ViewerLayout.TOGGLE_W);
		assertEquals(320 - ViewerLayout.TOGGLE_INSET, ViewerLayout.toggleX(320) + ViewerLayout.TOGGLE_W);
		assertEquals(80, ViewerLayout.TOGGLE_W);
		assertEquals(12, ViewerLayout.BUTTON_H);
	}

	@Test
	void panelShrinksToTheRoomBeforeOverlaying() {
		assertEquals(156, ViewerLayout.panelWidth(640, 320));
		assertEquals(156, ViewerLayout.panelWidth(480, 320));
		assertEquals(118, ViewerLayout.panelWidth(440, 320));
		for (int screen : new int[] {640, 480, 440}) {
			int left = ViewerLayout.guiLeft(screen, 320, 0, true);
			int w = ViewerLayout.panelWidth(screen, 320);
			int panel = ViewerLayout.panelX(screen, left, 320);
			assertFalse(ViewerLayout.overlays(panel, left, 320));
			assertEquals(left + 320 + ViewerLayout.GAP, panel);
			assertEquals((screen - (320 + ViewerLayout.GAP + w)) / 2, left); // the pair stays centered
		}
		// 420 and 427: even the narrowest panel does not fit: it keeps its minimum and overlays
		for (int screen : new int[] {420, 427, 430}) {
			assertEquals(ViewerLayout.MIN_W, ViewerLayout.panelWidth(screen, 320));
			assertTrue(ViewerLayout.tooNarrow(screen, 320));
			int left = ViewerLayout.guiLeft(screen, 320, (screen - 320) / 2, true);
			assertEquals((screen - 320) / 2, left);
			assertTrue(ViewerLayout.overlays(ViewerLayout.panelX(screen, left, 320), left, 320));
		}
		assertFalse(ViewerLayout.tooNarrow(434, 320)); // 112 exactly
	}

	@Test
	void buttonRowShrinksEvenlyAndStaysInTheWell() {
		for (int w = ViewerLayout.MIN_W; w <= ViewerLayout.PANEL_W; w++) {
			for (boolean close : new boolean[] {false, true}) {
				int[] row = ViewerLayout.buttonRow(w, close);
				int end = row[close ? 4 : 2] + row[close ? 5 : 3];
				assertTrue(end <= ViewerLayout.VIEW_X + ViewerLayout.viewW(w), "panel " + w + " close " + close);
				assertTrue(row[1] > 0 && row[3] > 0);
			}
		}
		// full width: natural sizes, as before
		int[] full = ViewerLayout.buttonRow(ViewerLayout.PANEL_W, true);
		assertEquals(ViewerLayout.RESET_W, full[1]);
		assertEquals(ViewerLayout.VIEW_X + ViewerLayout.RESET_W + ViewerLayout.ROW_GAP, full[2]);
		assertEquals(ViewerLayout.CLOSE_W, full[5]);
		// narrowest with Close: all three scaled by the same factor
		int[] narrow = ViewerLayout.buttonRow(ViewerLayout.MIN_W, true);
		assertTrue(narrow[1] < ViewerLayout.RESET_W && narrow[3] < ViewerLayout.WALK_W && narrow[5] < ViewerLayout.CLOSE_W);
		assertTrue(ViewerLayout.RESET_Y + ViewerLayout.BUTTON_H < 240);
	}

	@Test
	void tunerAndStationPairsFitScale4On1920() {
		// 480 scaled px: tuner 314 + 2 + 156 = 472 (4 px margin each side), station 304 + 2 + 156 = 462
		assertEquals(472, 314 + ViewerLayout.GAP + ViewerLayout.PANEL_W);
		assertEquals(156, ViewerLayout.panelWidth(480, 314));
		assertEquals(156, ViewerLayout.panelWidth(480, 304));
		assertEquals(4, ViewerLayout.guiLeft(480, 314, 83, true));
		assertEquals(9, ViewerLayout.guiLeft(480, 304, 88, true));
	}

	@Test
	void armorSetsAreOneListWithChainmail() {
		assertEquals(7, ArmorSets.FULL.size());
		assertTrue(ArmorSets.FULL.contains("chainmail"));
		assertEquals(ArmorSets.FULL, ArmorSets.ALL.subList(0, 7));
	}

	@Test
	void cornerButtonsSitInTheWellsBottomCornersAboveTheButtonRow() {
		for (int panelW : new int[] {ViewerLayout.PANEL_W, ViewerLayout.MIN_W}) {
			int[] left = ViewerLayout.cornerBox(panelW, false);
			int[] right = ViewerLayout.cornerBox(panelW, true);
			int viewRight = ViewerLayout.VIEW_X + ViewerLayout.viewW(panelW);
			assertEquals(ViewerLayout.VIEW_X + 2, left[0]);
			assertEquals(viewRight - 2, right[0] + right[2]); // follows the panel when it shrinks
			assertEquals(ViewerLayout.VIEW_Y + ViewerLayout.VIEW_H - 2, left[1] + left[2]);
			assertTrue(left[1] + left[2] < ViewerLayout.RESET_Y);
			assertTrue(left[0] + left[2] < right[0]);
		}
		assertEquals(18, ViewerLayout.cornerBox(ViewerLayout.PANEL_W, true)[2]);
	}
}
