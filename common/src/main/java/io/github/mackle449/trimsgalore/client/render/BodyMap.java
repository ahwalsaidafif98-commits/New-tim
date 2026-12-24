package io.github.mackle449.trimsgalore.client.render;

/**
 * Where a texel of the humanoid armor sheet sits on the player (pure): shared by Echoing (blooms) and Slime (the
 * scrolling gradient). Model pixels, from a fixed table of the 64x32 sheet; other sizes are item icons.
 */
public final class BodyMap {
	private BodyMap() {
	}

	/**
	 * Height on the player in model pixels (0 head top .. 32 soles) of a texel of the 64x32 humanoid armor sheet (both
	 * layers): head (0,0)-(32,16), legs/boots (0,16)-(16,32), body (16,16)-(40,32), arms (40,16)-(56,32); top faces =
	 * part top, bottom faces = part bottom. Other sizes (icons): {@code y * 2}.
	 */
	public static double bodyY(int x, int y, int w) {
		if (w != 64) {
			return y * 2;
		}
		if (y < 16) {
			if (y >= 8) {
				return y - 8;
			}
			return x >= 16 && x < 24 ? 8 : 0;
		}
		int off = x < 16 ? 20 : 8;
		int len = 12;
		if (y >= 20) {
			return off + (y - 20);
		}
		boolean topFace = x < 16 ? x >= 4 && x < 8 : x < 40 ? x >= 20 && x < 28 : x >= 44 && x < 48;
		return topFace ? off : off + len;
	}

	/**
	 * Sideways distance from the body's midline in model pixels (0 center, 4 body/head sides, 8 arm outsides) of a
	 * 64x32 sheet texel: front/back faces measure across, side faces sit at their edge, top/bottom faces count as the
	 * center. Other sizes (icons): {@code |x + 0.5 - 8|}.
	 */
	public static double bodyX(int x, int y, int w) {
		if (w != 64) {
			return Math.abs(x + 0.5 - 8);
		}
		double c = x + 0.5;
		if (y < 8) {
			return 0;
		}
		if (y < 16) {
			if (c < 8 || c >= 16 && c < 24) {
				return 4;
			}
			return c < 16 ? Math.abs(c - 12) : Math.abs(c - 28);
		}
		if (y < 20) {
			return x < 16 ? 2 : x < 40 ? 0 : 6;
		}
		if (x < 16) {
			if (c < 4) {
				return 4;
			}
			if (c < 8) {
				return c - 4;
			}
			if (c < 12) {
				return 0;
			}
			return 16 - c;
		}
		if (x < 40) {
			if (c < 20 || c >= 28 && c < 32) {
				return 4;
			}
			return c < 28 ? Math.abs(c - 24) : Math.abs(c - 36);
		}
		if (c < 44) {
			return 4;
		}
		if (c < 48) {
			return 4 + (c - 44);
		}
		if (c < 52) {
			return 8;
		}
		return 8 - (c - 52);
	}
}
