package io.github.mackle449.trimsgalore.client;

/**
 * Where the shared 3D panel ({@link PreviewViewer}) goes, and its parts' sizes (panel-relative): pure numbers, so
 * both screens place it identically and a test can pin them.
 */
public final class ViewerLayout {
	/** The panel's full width; it shrinks to {@link #MIN_W} before it overlays the GUI. */
	public static final int PANEL_W = 156;
	public static final int MIN_W = 112;
	/** Space between the GUI and the panel. */
	public static final int GAP = 2;
	public static final int VIEW_X = 4;
	public static final int VIEW_Y = 6;
	/** The well is {@link #viewW} wide (panel width minus a {@link #VIEW_X} margin each side). */
	public static final int VIEW_H = 208;
	public static final int RESET_Y = 220;
	public static final int RESET_W = 40;
	public static final int WALK_W = 54;
	/** The "3D: Off" close button of the panel's button row (shown only when the panel lies over the GUI). */
	public static final int CLOSE_W = 44;
	public static final int ROW_GAP = 2;
	public static final int BUTTON_H = 12;
	/** The 3D toggle, the same on every screen: top-right of the GUI, {@link #TOGGLE_INSET} from the right edge and {@link #TOGGLE_Y} from the top. */
	public static final int TOGGLE_W = 80;
	public static final int TOGGLE_INSET = 8;
	public static final int TOGGLE_Y = 4;

	/** The two picker icon buttons in the well's bottom corners (user, 2026-12-02): square, inset from the well's edges. */
	public static final int CORNER = 18;
	public static final int CORNER_INSET = 2;

	private ViewerLayout() {
	}

	/** A corner button, panel-relative: {x, y, size}; left or right bottom corner of the well, above the button row. */
	public static int[] cornerBox(int panelW, boolean right) {
		int x = right ? VIEW_X + viewW(panelW) - CORNER_INSET - CORNER : VIEW_X + CORNER_INSET;
		return new int[] {x, VIEW_Y + VIEW_H - CORNER_INSET - CORNER, CORNER};
	}

	/** The toggle's left edge relative to the GUI. */
	public static int toggleX(int imageWidth) {
		return imageWidth - TOGGLE_INSET - TOGGLE_W;
	}

	/** The panel's width: the room beside the GUI, between {@link #MIN_W} and {@link #PANEL_W}. */
	public static int panelWidth(int screenWidth, int imageWidth) {
		return Math.clamp(screenWidth - imageWidth - GAP, MIN_W, PANEL_W);
	}

	/** True when even the narrowest panel does not fit beside the GUI. */
	public static boolean tooNarrow(int screenWidth, int imageWidth) {
		return screenWidth - imageWidth - GAP < MIN_W;
	}

	public static int viewW(int panelW) {
		return panelW - 2 * VIEW_X;
	}

	/**
	 * The button row, panel-relative: {resetX, resetW, walkX, walkW, closeX, closeW}. Natural widths; if the row is
	 * wider than the well (narrow panel), every button shrinks by the same factor. Without Close its slot is dropped.
	 */
	public static int[] buttonRow(int panelW, boolean withClose) {
		int[] natural = withClose ? new int[] {RESET_W, WALK_W, CLOSE_W} : new int[] {RESET_W, WALK_W};
		int gaps = ROW_GAP * (natural.length - 1);
		int sum = 0;
		for (int w : natural) {
			sum += w;
		}
		int room = viewW(panelW) - gaps;
		int[] row = new int[6];
		int x = VIEW_X;
		for (int i = 0; i < natural.length; i++) {
			int w = sum <= room ? natural[i] : natural[i] * room / sum;
			row[2 * i] = x;
			row[2 * i + 1] = w;
			x += w + ROW_GAP;
		}
		return row;
	}

	/**
	 * The GUI's left edge: with the panel open and room for both, the pair is centered; else {@code defaultLeft} (the
	 * screen's own centered position).
	 */
	public static int guiLeft(int screenWidth, int imageWidth, int defaultLeft, boolean open) {
		if (!open || tooNarrow(screenWidth, imageWidth)) {
			return defaultLeft;
		}
		return (screenWidth - (imageWidth + GAP + panelWidth(screenWidth, imageWidth))) / 2;
	}

	/** The panel's left edge: beside the GUI, or against the screen's right edge (over the GUI) when even the narrowest does not fit. */
	public static int panelX(int screenWidth, int guiLeft, int imageWidth) {
		int w = panelWidth(screenWidth, imageWidth);
		return Math.max(0, Math.min(guiLeft + imageWidth + GAP, screenWidth - w));
	}

	/** True when the panel could not fit beside the GUI and lies over it. */
	public static boolean overlays(int panelX, int guiLeft, int imageWidth) {
		return panelX < guiLeft + imageWidth + GAP;
	}

	/** True if the point is inside the panel's box (the GUI's height tall). */
	public static boolean inPanel(double mx, double my, int panelX, int panelW, int top, int imageHeight) {
		return mx >= panelX && mx < panelX + panelW && my >= top && my < top + imageHeight;
	}

	/** True if the point is inside the view well. */
	public static boolean inView(double mx, double my, int panelX, int panelW, int top) {
		return mx >= panelX + VIEW_X && mx < panelX + VIEW_X + viewW(panelW) && my >= top + VIEW_Y && my < top + VIEW_Y + VIEW_H;
	}
}
