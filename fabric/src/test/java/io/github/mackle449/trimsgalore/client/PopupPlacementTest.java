package io.github.mackle449.trimsgalore.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class PopupPlacementTest {
	private static final int W = 100;
	private static final int H = 60;
	private static final int[] BUTTON = {200, 100, 40, 14};

	@Test
	void belowWhenItFits() {
		assertArrayEquals(new int[] {200, 116}, PopupPlacement.place(BUTTON, W, H, 600, 400, List.of()));
	}

	@Test
	void belowSlidesLeftToStayOnScreen() {
		assertArrayEquals(new int[] {500, 116}, PopupPlacement.place(new int[] {560, 100, 40, 14}, W, H, 600, 400, List.of()));
	}

	@Test
	void aboveWhenBelowRunsOffTheBottom() {
		assertArrayEquals(new int[] {200, 100 - 2 - H}, PopupPlacement.place(BUTTON, W, H, 600, 150, List.of()));
	}

	@Test
	void rightWhenNeitherBelowNorAboveFits() {
		// a 110-tall screen and a 90-tall popup: neither under nor over fits
		int[] button = {10, 50, 40, 14};
		assertArrayEquals(new int[] {52, 20}, PopupPlacement.place(button, W, 90, 600, 110, List.of()));
	}

	@Test
	void leftWhenRightRunsOffTheScreen() {
		int[] button = {560, 50, 40, 14};
		assertArrayEquals(new int[] {560 - 2 - W, 20}, PopupPlacement.place(button, W, 90, 600, 110, List.of()));
	}

	@Test
	void keepOutSkipsToTheNextSide() {
		// the window sits right under the button: below is covered, above is free
		List<int[]> windows = List.of(new int[] {190, 114, 80, 80});
		assertArrayEquals(new int[] {200, 38}, PopupPlacement.place(BUTTON, W, H, 600, 400, windows));
	}

	@Test
	void keepOutOnEverySideFallsBackToBelowTouchingTheButton() {
		List<int[]> windows = List.of(new int[] {0, 0, 600, 400});
		assertArrayEquals(new int[] {200, 116}, PopupPlacement.place(BUTTON, W, H, 600, 400, windows));
	}

	@Test
	void nothingFitsTheScreenClampsBelow() {
		assertArrayEquals(new int[] {0, 0}, PopupPlacement.place(BUTTON, 700, 500, 600, 400, List.of()));
	}
}
