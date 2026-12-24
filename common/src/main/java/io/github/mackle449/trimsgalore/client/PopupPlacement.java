package io.github.mackle449.trimsgalore.client;

import java.util.List;

/**
 * Where a popup goes: adjacent to the button that opened it (user, 2026-12-02). Pure numbers (screen coordinates), so
 * every popup on both screens places itself by one rule and a test can pin each fallback.
 *
 * <p>Sides in order: below (left edges aligned), above (left edges aligned), right (top edges aligned), left (top edges
 * aligned), each {@link #GAP} px from the button and slid along that edge to stay on screen. The first spot fully on
 * screen that covers no keep-out box wins; if none avoids the keep-out boxes, the first fully-on-screen spot wins (so
 * below/above, touching the button); if none fits the screen at all, below clamped into the screen.
 */
public final class PopupPlacement {
	/** The space between the button and the popup. */
	public static final int GAP = 2;

	private PopupPlacement() {
	}

	/**
	 * @param button   {x, y, w, h} of the opening button
	 * @param w        popup width
	 * @param h        popup height
	 * @param keepOut  boxes {x, y, w, h} the popup should not cover (the tuner's preview windows)
	 * @return the popup's {x, y}
	 */
	public static int[] place(int[] button, int w, int h, int screenW, int screenH, List<int[]> keepOut) {
		int bx = button[0];
		int by = button[1];
		int bw = button[2];
		int bh = button[3];
		int[][] spots = {
			{slide(bx, w, screenW), by + bh + GAP}, // below
			{slide(bx, w, screenW), by - GAP - h}, // above
			{bx + bw + GAP, slide(by, h, screenH)}, // right
			{bx - GAP - w, slide(by, h, screenH)}, // left
		};
		int[] firstOnScreen = null;
		for (int[] s : spots) {
			if (!onScreen(s, w, h, screenW, screenH)) {
				continue;
			}
			if (firstOnScreen == null) {
				firstOnScreen = s;
			}
			if (keepOut.stream().noneMatch(k -> overlaps(s, w, h, k))) {
				return s;
			}
		}
		if (firstOnScreen != null) {
			return firstOnScreen;
		}
		return new int[] {slide(bx, w, screenW), Math.max(0, Math.min(by + bh + GAP, screenH - h))};
	}

	/** {@code start} moved the least needed so [start, start + size) lies in [0, limit) (start 0 if it cannot). */
	static int slide(int start, int size, int limit) {
		return Math.max(0, Math.min(start, limit - size));
	}

	private static boolean onScreen(int[] s, int w, int h, int screenW, int screenH) {
		return s[0] >= 0 && s[1] >= 0 && s[0] + w <= screenW && s[1] + h <= screenH;
	}

	private static boolean overlaps(int[] s, int w, int h, int[] k) {
		return s[0] < k[0] + k[2] && s[0] + w > k[0] && s[1] < k[1] + k[3] && s[1] + h > k[1];
	}
}
