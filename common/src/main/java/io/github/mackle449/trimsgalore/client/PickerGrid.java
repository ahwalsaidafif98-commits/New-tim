package io.github.mackle449.trimsgalore.client;

/**
 * The paging math of {@link IconPicker}'s grid (pure): square cells of {@link #CELL} px in a frame of
 * {@link #PAD} px padding, with {@link #BAR} px reserved at the right for the scrollbar (always, so the columns never
 * change when the entry count does). The scrollbar exists only when the entries overflow the visible rows.
 *
 * @param cols  columns (at least 1)
 * @param rows  visible rows (at least 1)
 * @param count entries
 */
public record PickerGrid(int cols, int rows, int count) {
	public static final int CELL = 18;
	public static final int PAD = 3;
	public static final int BAR = 6;

	public PickerGrid {
		cols = Math.max(1, cols);
		rows = Math.max(1, rows);
		count = Math.max(0, count);
	}

	/** The grid that fits a frame of {@code width} x {@code height} px (the height left under any tab row). */
	public static PickerGrid fit(int width, int height, int count) {
		return new PickerGrid((width - 2 * PAD - BAR) / CELL, (height - 2 * PAD) / CELL, count);
	}

	/** Frame width for {@code cols} columns. */
	public static int widthFor(int cols) {
		return 2 * PAD + BAR + cols * CELL;
	}

	/** Side padding inside a footer button, each side, around its label. */
	public static final int FOOTER_PAD = 4;
	/** Padding inside a tab, each side, around its title. */
	public static final int TAB_PAD = 5;

	/** Width the tab row needs for titles of the given pixel widths (tabs start 1 px in and sit 1 px apart). */
	public static int tabsWidth(int[] titleWidths) {
		int total = 2;
		for (int tw : titleWidths) {
			total += tw + 2 * TAB_PAD + 1;
		}
		return total - 1 + (titleWidths.length == 0 ? 1 : 0);
	}

	/** Width a footer button with a label of {@code labelWidth} px needs (the button sits {@link #PAD} px in from the frame). */
	public static int footerWidth(int labelWidth) {
		return labelWidth + 2 * FOOTER_PAD + 2 * PAD;
	}

	/** Width the "nothing here" text needs (drawn 2 px into the grid). */
	public static int emptyWidth(int textWidth) {
		return textWidth + 2 + 2 * PAD;
	}

	/** The widest of the fixed texts' widths (0 = none). */
	public static int minTextWidth(int... widths) {
		int m = 0;
		for (int w : widths) {
			m = Math.max(m, w);
		}
		return m;
	}

	/**
	 * A picker frame's width. Tabbed: the whole box. Otherwise just the columns the entries use, at least one column.
	 * Either way never narrower than {@code minText} (the widest fixed label) and never narrower than one grid column.
	 */
	public static int frameWidth(boolean tabbed, int boxWidth, int cols, int count, int minText) {
		int grid = tabbed ? boxWidth : Math.min(boxWidth, widthFor(Math.max(1, Math.min(cols, count))));
		return Math.max(Math.max(grid, minText), widthFor(1));
	}

	/** Frame height for {@code rows} rows. */
	public static int heightFor(int rows) {
		return 2 * PAD + rows * CELL;
	}

	/** Rows all entries need. */
	public int totalRows() {
		return (count + cols - 1) / cols;
	}

	public boolean overflows() {
		return totalRows() > rows;
	}

	/** The largest scroll offset, in rows. */
	public int maxScroll() {
		return Math.max(0, totalRows() - rows);
	}

	public int clamp(int scroll) {
		return Math.max(0, Math.min(scroll, maxScroll()));
	}

	/** {@code scroll} moved one row per wheel notch (positive wheel = up), clamped. */
	public int scrolled(int scroll, double wheel) {
		return clamp(scroll - (int) Math.signum(wheel));
	}

	/** Index of the entry at grid-relative pixel ({@code x}, {@code y}) with {@code scroll} rows scrolled off, or -1. */
	public int indexAt(int scroll, int x, int y) {
		if (x < 0 || y < 0 || x >= cols * CELL || y >= rows * CELL) {
			return -1;
		}
		int index = (clamp(scroll) + y / CELL) * cols + x / CELL;
		return index < count ? index : -1;
	}

	/** Scrollbar thumb height in px for a track of {@code track} px (the whole track when nothing overflows). */
	public int thumbHeight(int track) {
		return overflows() ? Math.max(8, track * rows / totalRows()) : track;
	}

	/** Scrollbar thumb offset in px from the track top. */
	public int thumbOffset(int scroll, int track) {
		int max = maxScroll();
		return max == 0 ? 0 : (track - thumbHeight(track)) * clamp(scroll) / max;
	}
}
