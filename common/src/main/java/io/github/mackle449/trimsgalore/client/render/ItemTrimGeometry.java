package io.github.mackle449.trimsgalore.client.render;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * The extruded "generated item" geometry for one texture layer, as face specs (model space 0..16, UVs in
 * texture space 0..16). A faithful port of vanilla {@code ItemModelGenerator.bakeExtrudedSprite} /
 * {@code bakeSideFaces} / {@code getSideFaces} (26.3), taking an alpha mask instead of a {@code SpriteContents}
 * so it works on our runtime textures and is unit-testable. Vanilla collects side faces in a {@code HashSet};
 * we emit them in scan order (order does not affect rendering).
 */
public final class ItemTrimGeometry {
	static final float MIN_Z = 7.5f;
	static final float MAX_Z = 8.5f;
	static final float UV_SHRINK = 0.1f;

	/** Pixel transparency test; vanilla treats alpha == 0 as transparent. */
	@FunctionalInterface
	public interface AlphaMask {
		boolean isTransparent(int x, int y);
	}

	public record Face(Vector3fc from, Vector3fc to, float u0, float v0, float u1, float v1, Direction direction) {
	}

	/** Vanilla's {@code ItemModelGenerator.SideDirection}: the face direction and which neighbor is checked. */
	private enum Side {
		UP(Direction.UP),
		DOWN(Direction.DOWN),
		LEFT(Direction.EAST),
		RIGHT(Direction.WEST);

		final Direction direction;

		Side(Direction direction) {
			this.direction = direction;
		}

		boolean isHorizontal() {
			return this == UP || this == DOWN;
		}
	}

	private ItemTrimGeometry() {
	}

	public static List<Face> faces(int width, int height, AlphaMask mask) {
		List<Face> faces = new ArrayList<>();
		Vector3f from = new Vector3f(0, 0, MIN_Z);
		Vector3f to = new Vector3f(16, 16, MAX_Z);
		faces.add(new Face(from, to, 0, 0, 16, 16, Direction.SOUTH));
		faces.add(new Face(from, to, 16, 0, 0, 16, Direction.NORTH));
		float xScale = 16.0f / width;
		float yScale = 16.0f / height;
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				if (transparent(mask, x, y, width, height)) {
					continue;
				}
				for (Side side : Side.values()) {
					int nx = x - side.direction.getStepX();
					int ny = y - side.direction.getStepY();
					if (transparent(mask, nx, ny, width, height)) {
						faces.add(sideFace(side, x, y, xScale, yScale));
					}
				}
			}
		}
		return faces;
	}

	private static boolean transparent(AlphaMask mask, int x, int y, int width, int height) {
		return x < 0 || y < 0 || x >= width || y >= height || mask.isTransparent(x, y);
	}

	private static Face sideFace(Side side, int px, int py, float xScale, float yScale) {
		float x = px;
		float y = py;
		float u0 = x + UV_SHRINK;
		float u1 = x + 1 - UV_SHRINK;
		float v0;
		float v1;
		if (side.isHorizontal()) {
			v0 = y + UV_SHRINK;
			v1 = y + 1 - UV_SHRINK;
		} else {
			v0 = y + 1 - UV_SHRINK;
			v1 = y + UV_SHRINK;
		}
		float x0 = x;
		float y0 = y;
		float x1 = x;
		float y1 = y;
		switch (side) {
			case UP -> x1 += 1;
			case DOWN -> {
				x1 += 1;
				y0 += 1;
				y1 += 1;
			}
			case LEFT -> y1 += 1;
			case RIGHT -> {
				x0 += 1;
				x1 += 1;
				y1 += 1;
			}
		}
		x0 *= xScale;
		x1 *= xScale;
		y0 *= yScale;
		y1 *= yScale;
		y0 = 16 - y0;
		y1 = 16 - y1;
		Vector3f from;
		Vector3f to;
		switch (side) {
			case UP -> {
				from = new Vector3f(x0, y0, MIN_Z);
				to = new Vector3f(x1, y0, MAX_Z);
			}
			case DOWN -> {
				from = new Vector3f(x0, y1, MIN_Z);
				to = new Vector3f(x1, y1, MAX_Z);
			}
			case LEFT -> {
				from = new Vector3f(x0, y0, MIN_Z);
				to = new Vector3f(x0, y1, MAX_Z);
			}
			case RIGHT -> {
				from = new Vector3f(x1, y0, MIN_Z);
				to = new Vector3f(x1, y1, MAX_Z);
			}
			default -> throw new UnsupportedOperationException();
		}
		return new Face(from, to, u0 * xScale, v0 * yScale, u1 * xScale, v1 * yScale, side.direction);
	}
}
