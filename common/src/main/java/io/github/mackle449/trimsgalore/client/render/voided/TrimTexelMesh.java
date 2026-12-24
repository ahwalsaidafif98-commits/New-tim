package io.github.mackle449.trimsgalore.client.render.voided;

import java.util.Arrays;
import java.util.List;

/**
 * Voided's geometry: one small quad per opaque trim texel, on the model face that owns that texel, optionally pushed
 * out along the face normal. The end portal shader has no texture mask, so the mesh is the mask: only trim texels get
 * geometry. Pure; the caller supplies faces as plain arrays (from {@code ModelPart.Polygon}s) or uses
 * {@link #itemSlab} for a flat item layer.
 *
 * <p>Worn armor uses offset 0 and wins the depth test by a stronger view-offset layering instead
 * ({@code VoidedPipeline}): scaling view space toward the camera keeps every quad's screen footprint, where a normal
 * offset grows it at silhouette edges (1-px slivers off the trim, seen in the spike).
 */
public final class TrimTexelMesh {
	private static final float EPS = 1e-4f;

	private TrimTexelMesh() {
	}

	/**
	 * A quad face: four corners ({@code xyz}, 12 floats, in winding order), their texture coordinates ({@code uv}, 8
	 * floats, 0-1 over the texture) and the outward unit normal. The corners must span an axis-aligned UV rectangle.
	 */
	public record Face(float[] xyz, float[] uv, float nx, float ny, float nz) {
	}

	/** A texture's opacity, row-major. */
	public record Mask(int width, int height, boolean[] opaque) {
		public boolean at(int x, int y) {
			return x >= 0 && y >= 0 && x < width && y < height && opaque[y * width + x];
		}

		/** Opaque where {@code alpha} (0-255 per texel, row-major) is above 0. */
		public static Mask ofAlpha(int width, int height, int[] alpha) {
			boolean[] opaque = new boolean[alpha.length];
			for (int i = 0; i < opaque.length; i++) {
				opaque[i] = alpha[i] > 0;
			}
			return new Mask(width, height, opaque);
		}
	}

	/**
	 * The texel quads of {@code faces} over {@code mask}: 12 floats (4 corners) per quad, in each face's winding order,
	 * {@code offset} out along the face normal. A texel belongs to a face if its center lies inside the face's UV
	 * rectangle; faces with no UV area or a UV shape that isn't an axis-aligned rectangle add nothing.
	 */
	public static float[] build(List<Face> faces, Mask mask, float offset) {
		Buffer out = new Buffer();
		for (Face face : faces) {
			float uMin = Float.MAX_VALUE, uMax = -Float.MAX_VALUE, vMin = Float.MAX_VALUE, vMax = -Float.MAX_VALUE;
			for (int k = 0; k < 4; k++) {
				uMin = Math.min(uMin, face.uv[k * 2]);
				uMax = Math.max(uMax, face.uv[k * 2]);
				vMin = Math.min(vMin, face.uv[k * 2 + 1]);
				vMax = Math.max(vMax, face.uv[k * 2 + 1]);
			}
			if (uMax - uMin < EPS / mask.width() || vMax - vMin < EPS / mask.height()) {
				continue;
			}
			// Corner k of the face sits at (cu, cv) in {0,1}^2 of its UV rectangle; corner[cu * 2 + cv] is its position.
			float[][] corner = new float[4][];
			int[] cu = new int[4];
			int[] cv = new int[4];
			for (int k = 0; k < 4; k++) {
				cu[k] = face.uv[k * 2] > (uMin + uMax) / 2 ? 1 : 0;
				cv[k] = face.uv[k * 2 + 1] > (vMin + vMax) / 2 ? 1 : 0;
				corner[cu[k] * 2 + cv[k]] = new float[] {face.xyz[k * 3], face.xyz[k * 3 + 1], face.xyz[k * 3 + 2]};
			}
			if (Arrays.stream(corner).anyMatch(c -> c == null)) {
				continue;
			}
			float[] off = {face.nx * offset, face.ny * offset, face.nz * offset};
			int x0 = (int) Math.ceil(uMin * mask.width() - 0.5f - EPS);
			int x1 = (int) Math.floor(uMax * mask.width() - 0.5f + EPS);
			int y0 = (int) Math.ceil(vMin * mask.height() - 0.5f - EPS);
			int y1 = (int) Math.floor(vMax * mask.height() - 0.5f + EPS);
			for (int ty = y0; ty <= y1; ty++) {
				for (int tx = x0; tx <= x1; tx++) {
					if (!mask.at(tx, ty)) {
						continue;
					}
					for (int k = 0; k < 4; k++) {
						// This texel's corner on the same side as face corner k, so the quad keeps the face's winding.
						float s = ((tx + cu[k]) / (float) mask.width() - uMin) / (uMax - uMin);
						float t = ((ty + cv[k]) / (float) mask.height() - vMin) / (vMax - vMin);
						for (int a = 0; a < 3; a++) {
							out.add((1 - s) * (1 - t) * corner[0][a] + s * (1 - t) * corner[2][a]
								+ (1 - s) * t * corner[1][a] + s * t * corner[3][a] + off[a]);
						}
					}
				}
			}
		}
		return out.toArray();
	}

	/**
	 * A generated item layer as texel geometry, in item model space (texture x right, y down mapped to model x, 1 - y):
	 * per opaque texel a front quad (+z at {@code zFront}) and a back quad (-z at {@code zBack}), plus a side quad on each
	 * edge whose neighbor is transparent or off the texture, spanning the slab (as vanilla's generated models do).
	 */
	public static float[] itemSlab(Mask mask, float zBack, float zFront) {
		Buffer out = new Buffer();
		float w = mask.width(), h = mask.height();
		for (int ty = 0; ty < mask.height(); ty++) {
			for (int tx = 0; tx < mask.width(); tx++) {
				if (!mask.at(tx, ty)) {
					continue;
				}
				float x0 = tx / w, x1 = (tx + 1) / w, yTop = 1 - ty / h, yBottom = 1 - (ty + 1) / h;
				out.quad(x0, yBottom, zFront, x1, yBottom, zFront, x1, yTop, zFront, x0, yTop, zFront);
				out.quad(x0, yBottom, zBack, x0, yTop, zBack, x1, yTop, zBack, x1, yBottom, zBack);
				if (!mask.at(tx - 1, ty)) {
					out.quad(x0, yBottom, zBack, x0, yBottom, zFront, x0, yTop, zFront, x0, yTop, zBack);
				}
				if (!mask.at(tx + 1, ty)) {
					out.quad(x1, yBottom, zFront, x1, yBottom, zBack, x1, yTop, zBack, x1, yTop, zFront);
				}
				if (!mask.at(tx, ty - 1)) {
					out.quad(x0, yTop, zFront, x1, yTop, zFront, x1, yTop, zBack, x0, yTop, zBack);
				}
				if (!mask.at(tx, ty + 1)) {
					out.quad(x0, yBottom, zBack, x1, yBottom, zBack, x1, yBottom, zFront, x0, yBottom, zFront);
				}
			}
		}
		return out.toArray();
	}

	/** Quads in a {@link #build} or {@link #itemSlab} result. */
	public static int quadCount(float[] mesh) {
		return mesh.length / 12;
	}

	private static final class Buffer {
		private float[] data = new float[64 * 12];
		private int size;

		void add(float v) {
			if (size == data.length) {
				data = Arrays.copyOf(data, size * 2);
			}
			data[size++] = v;
		}

		void quad(float... corners) {
			for (float v : corners) {
				add(v);
			}
		}

		float[] toArray() {
			return Arrays.copyOf(data, size);
		}
	}
}
