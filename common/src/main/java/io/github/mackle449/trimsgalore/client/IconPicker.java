package io.github.mackle449.trimsgalore.client;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * The icon-picker popup every preview choice uses (Trimming Station and Dust Tuner), styled like the tuner's Load popup:
 * one frame, a grid of square slots holding real item renders, the entry's name as a tooltip on hover, a scrollbar only
 * when the entries overflow, optional tabs along the top. The screen owns one, draws it last ({@link #extract}) and
 * offers it clicks, wheel and keys first; it draws and hit-tests itself (no widgets). Only one picker is ever open per
 * screen: opening replaces whatever it showed. Esc or a click outside closes it (the click goes on to what is under
 * it, except on the button that opened it, whose own press toggles).
 */
public final class IconPicker {
	/** One slot: its icon (a real item), its name (the tooltip) and what choosing it does. */
	public record Entry(ItemStack icon, Component name, Runnable pick) {
	}

	/** A full-width button under the grid (the design lists' page switch): its label and what it does (it may reopen the picker). */
	public record Footer(Component label, Runnable action) {
	}

	/** One tab: its title and its entries. */
	public record Tab(Component title, List<Entry> entries) {
	}

	private static final Identifier SLOT_SPRITE = Identifier.withDefaultNamespace("container/slot");
	private static final int TAB_H = 14;
	private static final int TAB_PAD = PickerGrid.TAB_PAD;
	private static final int FOOTER_H = 16;
	private static final int FOOTER_BUTTON_H = 14;
	private static final Identifier BUTTON = Identifier.withDefaultNamespace("widget/button");
	private static final Identifier BUTTON_HOVER = Identifier.withDefaultNamespace("widget/button_highlighted");

	private boolean open;
	private int x;
	private int y;
	private int w;
	private int h;
	private int[] anchor = new int[4];
	private List<Tab> tabs = List.of();
	private int tab;
	private int scroll;
	private Footer footer;
	private int minText;

	/**
	 * The width a box of {@code box} px must grow to so every fixed text fits in it (tab titles, footer label, the empty
	 * text): screens use it for the box they place and keep clear of other windows.
	 */
	public static int widthFor(Font font, int box, List<Tab> tabs, Footer footer) {
		return Math.max(box, minText(font, tabs, footer));
	}

	private static int minText(Font font, List<Tab> tabs, Footer footer) {
		int need = PickerGrid.emptyWidth(font.width(Component.translatable("screen.trimsgalore.picker.empty")));
		if (tabs.size() > 1) {
			need = Math.max(need, PickerGrid.tabsWidth(tabs.stream().mapToInt(t -> font.width(t.title())).toArray()));
		}
		if (footer != null) {
			need = Math.max(need, PickerGrid.footerWidth(font.width(footer.label())));
		}
		return need;
	}

	public boolean isOpen() {
		return open;
	}

	public int tab() {
		return tab;
	}

	/**
	 * Opens the picker next to the button {@code anchor} ({left, top, width, height}, screen coordinates), in a box of at
	 * most {@code width} x {@code height} px, placed by {@link PopupPlacement} (below, above, right, left; clear of the
	 * {@code keepOut} boxes). A picker without tabs shrinks to its entries; one with tabs keeps the whole box.
	 */
	public void open(int[] anchor, int width, int height, int startTab, List<Tab> tabs, List<int[]> keepOut) {
		open(anchor, width, height, startTab, tabs, null, keepOut);
	}

	/** As {@link #open(int[], int, int, int, List, List)}, with a {@code footer} button inside the box's height (null = none). */
	public void open(int[] anchor, int width, int height, int startTab, List<Tab> tabs, Footer footer, List<int[]> keepOut) {
		this.footer = footer;
		this.tabs = List.copyOf(tabs);
		this.minText = minText(Minecraft.getInstance().font, this.tabs, footer);
		this.tab = Math.max(0, Math.min(startTab, this.tabs.size() - 1));
		this.w = Math.max(width, minText);
		this.h = height;
		this.anchor = anchor.clone();
		this.scroll = 0;
		this.open = !this.tabs.isEmpty();
		if (open) {
			int[] at = PopupPlacement.place(anchor, frameWidth(), frameHeight(), Minecraft.getInstance().getWindow().getGuiScaledWidth(),
				Minecraft.getInstance().getWindow().getGuiScaledHeight(), keepOut);
			this.x = at[0];
			this.y = at[1];
		}
	}

	public void close() {
		open = false;
	}

	private boolean tabbed() {
		return tabs.size() > 1;
	}

	private int footerHeight() {
		return footer == null ? 0 : FOOTER_H;
	}

	private int tabsHeight() {
		return tabbed() ? TAB_H : 0;
	}

	private List<Entry> entries() {
		return tabs.get(tab).entries();
	}

	private PickerGrid grid() {
		return PickerGrid.fit(w, h - tabsHeight() - footerHeight(), entries().size());
	}

	/** The frame's height: the box, or (no tabs) just what the entries need. */
	private int frameHeight() {
		PickerGrid grid = grid();
		return tabbed() ? h : Math.min(h - footerHeight(), PickerGrid.heightFor(Math.max(1, Math.min(grid.rows(), grid.totalRows())))) + footerHeight();
	}

	/** The frame's width: the box, or (no tabs) just the columns the entries use. */
	private int frameWidth() {
		PickerGrid grid = grid();
		return PickerGrid.frameWidth(tabbed(), w, grid.cols(), grid.count(), minText);
	}

	private int footerY() {
		return y + frameHeight() - FOOTER_H;
	}

	private boolean onFooter(double mx, double my) {
		return footer != null && mx >= x + PickerGrid.PAD && mx < x + frameWidth() - PickerGrid.PAD && my >= footerY() && my < footerY() + FOOTER_BUTTON_H;
	}

	private boolean inFrame(double mx, double my) {
		return mx >= x - 1 && my >= y - 1 && mx < x + frameWidth() + 1 && my < y + frameHeight() + 1;
	}

	private int gridX() {
		return x + PickerGrid.PAD;
	}

	private int gridY() {
		return y + PickerGrid.PAD + tabsHeight();
	}

	private int cellAt(double mx, double my) {
		return grid().indexAt(scroll, (int) Math.floor(mx - gridX()), (int) Math.floor(my - gridY()));
	}

	/** The tab under the point (screen coordinates), or -1. */
	private int tabAt(Font font, double mx, double my) {
		if (!tabbed() || my < y || my >= y + TAB_H) {
			return -1;
		}
		int tx = x + 1;
		for (int i = 0; i < tabs.size(); i++) {
			int tw = font.width(tabs.get(i).title()) + 2 * TAB_PAD;
			if (mx >= tx && mx < tx + tw) {
				return i;
			}
			tx += tw + 1;
		}
		return -1;
	}

	/** Test hook: the screen position of the center of entry {@code index} (current tab, scrolled to the top). */
	public double[] cellCenter(int index) {
		PickerGrid grid = grid();
		return new double[] {gridX() + (index % grid.cols()) * PickerGrid.CELL + 9, gridY() + (index / grid.cols()) * PickerGrid.CELL + 9};
	}

	/** Draws the picker (call last, over the widgets) and sets the hover tooltip. */
	public void extract(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (!open) {
			return;
		}
		int fw = frameWidth();
		int fh = frameHeight();
		g.fill(x - 1, y - 1, x + fw + 1, y + fh + 1, 0xFF555555);
		g.fill(x, y, x + fw, y + fh, 0xFFFFFFFF);
		g.fill(x + 1, y + 1, x + fw, y + fh, 0xFFC6C6C6);
		if (tabbed()) {
			int tx = x + 1;
			for (int i = 0; i < tabs.size(); i++) {
				int tw = font.width(tabs.get(i).title()) + 2 * TAB_PAD;
				boolean selected = i == tab;
				g.fill(tx, y + 1, tx + tw, y + TAB_H, selected ? 0xFFC6C6C6 : 0xFF8B8B8B);
				g.fill(tx, y + 1, tx + tw, y + 2, selected ? 0xFFFFFFFF : 0xFFA8A8A8);
				g.text(font, tabs.get(i).title(), tx + TAB_PAD, y + 4, selected ? 0xFF404040 : 0xFF303030, false);
				tx += tw + 1;
			}
			g.fill(x + 1, y + TAB_H, x + fw, y + TAB_H + 1, 0xFFFFFFFF);
		}
		if (footer != null) {
			boolean over = onFooter(mouseX, mouseY);
			g.blitSprite(RenderPipelines.GUI_TEXTURED, over ? BUTTON_HOVER : BUTTON, x + PickerGrid.PAD, footerY(), fw - 2 * PickerGrid.PAD, FOOTER_BUTTON_H);
			g.text(font, footer.label(), x + (fw - font.width(footer.label())) / 2, footerY() + 3, 0xFFFFFFFF, true);
		}
		List<Entry> entries = entries();
		PickerGrid grid = grid();
		scroll = grid.clamp(scroll);
		if (entries.isEmpty()) {
			g.text(font, Component.translatable("screen.trimsgalore.picker.empty"), gridX() + 2, gridY() + 4, 0xFF404040, false);
			return;
		}
		int hovered = cellAt(mouseX, mouseY);
		for (int row = 0; row < grid.rows(); row++) {
			for (int col = 0; col < grid.cols(); col++) {
				int index = (scroll + row) * grid.cols() + col;
				if (index >= entries.size()) {
					break;
				}
				int sx = gridX() + col * PickerGrid.CELL;
				int sy = gridY() + row * PickerGrid.CELL;
				g.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_SPRITE, sx, sy, PickerGrid.CELL, PickerGrid.CELL);
				g.item(entries.get(index).icon(), sx + 1, sy + 1);
				if (index == hovered) {
					g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x80FFFFFF);
				}
			}
		}
		if (grid.overflows()) { // the scrollbar exists only when the entries overflow
			int track = grid.rows() * PickerGrid.CELL;
			int bx = x + fw - PickerGrid.BAR;
			int ty = gridY() + grid.thumbOffset(scroll, track);
			int th = grid.thumbHeight(track);
			g.fill(bx, gridY(), bx + 4, gridY() + track, 0xFF000000);
			g.fill(bx, ty, bx + 4, ty + th, 0xFF808080);
			g.fill(bx, ty, bx + 3, ty + th - 1, 0xFFC0C0C0);
		}
		if (hovered >= 0) {
			g.setTooltipForNextFrame(font, List.of(entries.get(hovered).name()), Optional.empty(), mouseX, mouseY);
		}
	}

	/**
	 * Offers a click. True = consumed (inside the frame: a tab switches, a slot is chosen and closes the picker). A
	 * click outside closes the picker and returns false so it goes on; one on the opening button's own box is left alone.
	 */
	public boolean mouseClicked(Font font, double mx, double my, boolean left) {
		if (!open) {
			return false;
		}
		if (!inFrame(mx, my)) {
			boolean onAnchor = mx >= anchor[0] && my >= anchor[1] && mx < anchor[0] + anchor[2] && my < anchor[1] + anchor[3];
			if (!onAnchor) {
				open = false;
			}
			return false;
		}
		if (!left) {
			return true;
		}
		if (onFooter(mx, my)) {
			UiSounds.click();
			footer.action().run();
			return true;
		}
		int t = tabAt(font, mx, my);
		if (t >= 0) {
			UiSounds.click();
			tab = t;
			scroll = 0;
			return true;
		}
		int index = cellAt(mx, my);
		if (index >= 0) {
			Entry entry = entries().get(index);
			open = false;
			UiSounds.click();
			entry.pick().run();
		}
		return true;
	}

	/** The wheel over the frame scrolls the grid; true if consumed. */
	public boolean mouseScrolled(double mx, double my, double wheel) {
		if (!open || !inFrame(mx, my)) {
			return false;
		}
		scroll = grid().scrolled(scroll, wheel);
		return true;
	}

	/** Esc closes it; true if it was open. */
	public boolean escape() {
		boolean was = open;
		open = false;
		return was;
	}
}
