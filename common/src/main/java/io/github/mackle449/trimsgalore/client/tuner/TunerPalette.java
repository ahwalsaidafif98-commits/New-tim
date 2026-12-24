package io.github.mackle449.trimsgalore.client.tuner;

import io.github.mackle449.trimsgalore.trim.Oklab;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.TreeSet;

/**
 * The tuner's palette editor (pure): 8 opaque ARGB shades, the selected shade, pins and undo/redo. Exact ports of the
 * workbench Tuner tab (v189): {@code tuFill} (Blend: every unpinned shade an even OKLab blend of its nearest pins),
 * {@code tuAdjust} (whole-palette Sat / Bri / Con / Hue), Flip, {@code tuLoad}'s ramp / flat / reverse / rainbow, and
 * {@code tuPush} / {@code tuUndo} (64 steps; picker drags within 500 ms coalesce into one).
 */
public final class TunerPalette {
	public static final int SIZE = 8;
	private static final int HISTORY = 64;
	private static final long COALESCE_MS = 500;

	private int[] colors;
	private int selected;
	private final Set<Integer> pins = new TreeSet<>();
	private final Deque<int[]> history = new ArrayDeque<>();
	private final Deque<int[]> future = new ArrayDeque<>();
	private long historyTime;

	public TunerPalette(int[] colors) {
		this.colors = opaque(colors);
	}

	private static int[] opaque(int[] colors) {
		if (colors.length != SIZE) {
			throw new IllegalArgumentException("need " + SIZE + " colors");
		}
		int[] out = new int[SIZE];
		for (int i = 0; i < SIZE; i++) {
			out[i] = 0xFF000000 | colors[i];
		}
		return out;
	}

	public int[] colors() {
		return colors.clone();
	}

	public int color(int i) {
		return colors[i];
	}

	public int selected() {
		return selected;
	}

	public void select(int i) {
		selected = Math.clamp(i, 0, SIZE - 1);
	}

	public Set<Integer> pins() {
		return Set.copyOf(pins);
	}

	/** Double-click: pins or unpins shade {@code i}. */
	public void togglePin(int i) {
		if (!pins.remove(i)) {
			pins.add(i);
		}
	}

	public boolean canBlend() {
		return pins.size() >= 2;
	}

	public boolean canUndo() {
		return !history.isEmpty();
	}

	public boolean canRedo() {
		return !future.isEmpty();
	}

	/** {@code tuPush}: remembers the palette before an edit; {@code coalesce} merges edits closer than 500 ms. */
	public void push(boolean coalesce, long nowMs) {
		if (coalesce && nowMs - historyTime < COALESCE_MS) {
			historyTime = nowMs;
			return;
		}
		historyTime = coalesce ? nowMs : 0;
		history.push(colors.clone());
		if (history.size() > HISTORY) {
			history.removeLast();
		}
		future.clear();
	}

	/** {@code tuUndo}: -1 = undo, +1 = redo. */
	public void undo(int dir) {
		Deque<int[]> from = dir < 0 ? history : future;
		Deque<int[]> to = dir < 0 ? future : history;
		if (from.isEmpty()) {
			return;
		}
		to.push(colors.clone());
		colors = from.pop();
		historyTime = 0;
	}

	/** Everything the palette holds, copied (shades, selection, pins, undo and redo history). */
	public record Memory(int[] colors, int selected, Set<Integer> pins, java.util.List<int[]> history, java.util.List<int[]> future) {
	}

	public Memory memory() {
		return new Memory(colors.clone(), selected, Set.copyOf(pins), copyAll(history), copyAll(future));
	}

	/** Restores a {@link #memory()} (a copy: later edits don't touch the stored one). */
	public void restore(Memory m) {
		colors = opaque(m.colors());
		selected = Math.clamp(m.selected(), 0, SIZE - 1);
		pins.clear();
		pins.addAll(m.pins());
		history.clear();
		history.addAll(copyAll(m.history()));
		future.clear();
		future.addAll(copyAll(m.future()));
		historyTime = 0;
	}

	/** Copies a deque's steps in order (top first). */
	private static java.util.List<int[]> copyAll(java.util.Collection<int[]> steps) {
		java.util.List<int[]> out = new java.util.ArrayList<>();
		steps.forEach(s -> out.add(s.clone()));
		return out;
	}

	/** Sets the selected shade (a picker edit; drags coalesce). */
	public void setColor(int argb, long nowMs) {
		push(true, nowMs);
		colors[selected] = 0xFF000000 | argb;
	}

	/**
	 * Load picker: replaces only the unpinned shades with the loaded palette's shade at the same index, as one undo step.
	 * Pinned shades keep color and pin; the selection is unchanged. The game keeps pins (user, 2026-12-06); the workbench
	 * {@code tuLoad} (which clears them) is updated later in the workbench re-update pass.
	 */
	public void load(int[] palette) {
		int[] loaded = opaque(palette);
		push(false, 0);
		int[] next = colors.clone();
		for (int i = 0; i < SIZE; i++) {
			if (!pins.contains(i)) {
				next[i] = loaded[i];
			}
		}
		colors = next;
	}

	/** Replaces the palette without an undo step or pin change (a dust or piece loaded into the tuner). */
	public void set(int[] palette) {
		colors = opaque(palette);
		pins.clear();
	}

	/** Blend ({@code tuFill}): needs 2 pins; one undo step. */
	public void blend() {
		if (pins.size() < 2) {
			return;
		}
		push(false, 0);
		colors = fill(colors, pins);
	}

	/** The workbench's {@code tuFill} (pure): unpinned shades between pins blend evenly in OKLab, outside copy the nearest pin. */
	public static int[] fill(int[] palette, Set<Integer> pins) {
		int[] out = palette.clone();
		if (pins.size() < 2) {
			return out;
		}
		int[] ps = pins.stream().mapToInt(Integer::intValue).sorted().toArray();
		for (int i = 0; i < SIZE; i++) {
			if (pins.contains(i)) {
				continue;
			}
			int a = -1;
			int b = -1;
			for (int p : ps) {
				if (p < i) {
					a = p;
				}
				if (p > i && b < 0) {
					b = p;
				}
			}
			if (a < 0) {
				a = b;
			}
			if (b < 0) {
				b = a;
			}
			if (a < 0) {
				continue;
			}
			double t = a == b ? 0 : (double) (i - a) / (b - a);
			double[] qa = Oklab.fromArgb(palette[a]);
			double[] qb = Oklab.fromArgb(palette[b]);
			out[i] = Oklab.toArgb(qa[0] + (qb[0] - qa[0]) * t, qa[1] + (qb[1] - qa[1]) * t, qa[2] + (qb[2] - qa[2]) * t);
		}
		return out;
	}

	/** Whole-palette adjust ({@code tuAdjust}): {@code kind} sat / bri / con / hue, {@code n} steps (+-1, shift +-4). */
	public void adjust(String kind, int n) {
		push(false, 0);
		colors = adjust(colors, kind, n);
	}

	/** The workbench's {@code tuAdjust} (pure). */
	public static int[] adjust(int[] palette, String kind, int n) {
		double[][] q = new double[SIZE][];
		double meanL = 0;
		for (int i = 0; i < SIZE; i++) {
			q[i] = Oklab.fromArgb(palette[i]);
			meanL += q[i][0] / SIZE;
		}
		double f = Math.pow(1.05, n);
		int[] out = new int[SIZE];
		for (int i = 0; i < SIZE; i++) {
			double l = q[i][0];
			double c = Math.hypot(q[i][1], q[i][2]);
			double h = Math.atan2(q[i][2], q[i][1]);
			switch (kind) {
				case "sat" -> c *= f;
				case "bri" -> l += 0.03 * n;
				case "con" -> l = meanL + (l - meanL) * f;
				case "hue" -> h += n * 5 * Math.PI / 180;
				default -> throw new IllegalArgumentException(kind);
			}
			out[i] = Oklab.toArgb(Math.min(1, Math.max(0, l)), c * Math.cos(h), c * Math.sin(h));
		}
		return out;
	}

	/** Flip: reverses the palette, its pins and the selection. */
	public void flip() {
		push(false, 0);
		int[] out = new int[SIZE];
		for (int i = 0; i < SIZE; i++) {
			out[i] = colors[SIZE - 1 - i];
		}
		colors = out;
		Set<Integer> flipped = new TreeSet<>();
		pins.forEach(p -> flipped.add(SIZE - 1 - p));
		pins.clear();
		pins.addAll(flipped);
		selected = SIZE - 1 - selected;
	}

	/** The workbench's {@code rgb2hsv}: {h 0-360, s, v}. */
	public static double[] rgbToHsv(int argb) {
		double r = ((argb >> 16) & 0xFF) / 255.0;
		double g = ((argb >> 8) & 0xFF) / 255.0;
		double b = (argb & 0xFF) / 255.0;
		double mx = Math.max(r, Math.max(g, b));
		double mn = Math.min(r, Math.min(g, b));
		double d = mx - mn;
		double h = 0;
		if (d > 0) {
			if (mx == r) {
				h = ((g - b) / d) % 6;
			} else if (mx == g) {
				h = (b - r) / d + 2;
			} else {
				h = (r - g) / d + 4;
			}
			h *= 60;
			if (h < 0) {
				h += 360;
			}
		}
		return new double[] {h, mx > 0 ? d / mx : 0, mx};
	}

	/** The workbench's {@code hsv2rgb} as opaque ARGB. */
	public static int hsvToRgb(double h, double s, double v) {
		int r = hsvChannel(5, h, s, v);
		int g = hsvChannel(3, h, s, v);
		int b = hsvChannel(1, h, s, v);
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	private static int hsvChannel(int n, double h, double s, double v) {
		double k = (n + h / 60) % 6;
		return (int) Math.round((v - v * s * Math.max(0, Math.min(k, Math.min(4 - k, 1)))) * 255);
	}
}
