package io.github.mackle449.trimsgalore.trim;

import java.util.Arrays;

/**
 * One 64x32 layer of a {@link TrimDesign}: 2048 cells of 4 bits each, packed two per byte (1024 bytes, row-major;
 * the even cell index is the low nibble). Cell values: 0 empty, 1 drawn (shade generated from the shape), 2-9 a
 * pinned palette shade 0-7. Values 10-15 fit the 4 bits but are invalid ({@link TrimDesign#validate()} rejects them).
 * Immutable: {@link #with} returns a copy.
 */
public final class Cells {
	public static final int WIDTH = 64;
	public static final int HEIGHT = 32;
	public static final int COUNT = WIDTH * HEIGHT;
	public static final int PACKED_BYTES = COUNT / 2;

	public static final int EMPTY = 0;
	public static final int DRAWN = 1;
	/** Largest valid cell value (pinned shade 7). */
	public static final int MAX_VALUE = 9;
	/** Cell value pinning palette shade {@code shade} (0-7). */
	public static int pinned(int shade) {
		if (shade < 0 || shade > 7) {
			throw new IllegalArgumentException("shade " + shade);
		}
		return shade + 2;
	}

	private static final Cells BLANK = new Cells(new byte[PACKED_BYTES]);

	private final byte[] packed;
	/** {@link #hashCode}, computed on first use (0 = not yet): render caches hash cells several times a frame. */
	private int hash;

	private Cells(byte[] packed) {
		this.packed = packed;
	}

	public static Cells empty() {
		return BLANK;
	}

	/** Copies {@code packed}; it must be exactly {@link #PACKED_BYTES} long. */
	public static Cells ofPacked(byte[] packed) {
		if (packed.length != PACKED_BYTES) {
			throw new IllegalArgumentException("expected " + PACKED_BYTES + " packed bytes, got " + packed.length);
		}
		return new Cells(packed.clone());
	}

	public byte[] toPacked() {
		return packed.clone();
	}

	private static int index(int x, int y) {
		if (x < 0 || x >= WIDTH || y < 0 || y >= HEIGHT) {
			throw new IndexOutOfBoundsException("cell " + x + "," + y);
		}
		return y * WIDTH + x;
	}

	public int get(int x, int y) {
		return get(index(x, y));
	}

	private int get(int i) {
		int b = packed[i >> 1];
		return (i & 1) == 0 ? b & 0xF : (b >> 4) & 0xF;
	}

	/** A copy with one cell set; {@code value} is any 4-bit value (0-15), so tests can build invalid cells. */
	public Cells with(int x, int y, int value) {
		if (value < 0 || value > 15) {
			throw new IllegalArgumentException("cell value " + value);
		}
		int i = index(x, y);
		byte[] copy = packed.clone();
		int b = copy[i >> 1];
		copy[i >> 1] = (byte) ((i & 1) == 0 ? (b & 0xF0) | value : (b & 0x0F) | (value << 4));
		return new Cells(copy);
	}

	/** True if no cell is drawn or pinned. */
	public boolean isEmpty() {
		for (byte b : packed) {
			if (b != 0) {
				return false;
			}
		}
		return true;
	}

	/** True if every cell is 0-{@link #MAX_VALUE}. */
	public boolean valuesInRange() {
		for (int i = 0; i < COUNT; i++) {
			if (get(i) > MAX_VALUE) {
				return false;
			}
		}
		return true;
	}

	/** True if some cell inside the rectangle is drawn or pinned. */
	public boolean anySet(int x, int y, int w, int h) {
		for (int cy = y; cy < y + h; cy++) {
			for (int cx = x; cx < x + w; cx++) {
				if (get(cx, cy) != EMPTY) {
					return true;
				}
			}
		}
		return false;
	}

	/** A copy keeping only the cells inside the regions of {@code layer}; everything else is cleared. */
	Cells restrictedTo(java.util.List<PieceRegions.Region> regions, int layer) {
		byte[] copy = new byte[PACKED_BYTES];
		for (PieceRegions.Region r : regions) {
			if (r.layer() != layer) {
				continue;
			}
			for (int cy = r.y(); cy < r.y() + r.h(); cy++) {
				for (int cx = r.x(); cx < r.x() + r.w(); cx++) {
					int v = get(cx, cy);
					if (v != EMPTY) {
						int i = index(cx, cy);
						copy[i >> 1] |= (byte) ((i & 1) == 0 ? v : v << 4);
					}
				}
			}
		}
		return new Cells(copy);
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof Cells other && Arrays.equals(packed, other.packed);
	}

	@Override
	public int hashCode() {
		int h = hash;
		if (h == 0) {
			h = Arrays.hashCode(packed);
			hash = h;
		}
		return h;
	}

	@Override
	public String toString() {
		return "Cells[" + (isEmpty() ? "empty" : "hash " + Integer.toHexString(hashCode())) + "]";
	}
}
