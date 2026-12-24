package io.github.mackle449.trimsgalore.client.mortar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.joml.Vector3f;

/**
 * Crops a flat item at the bowl floor: the item sinks {@code sink} whole bowl pixels, and every quad is clipped at
 * that plane (positions and UVs interpolated), so nothing below the floor is ever drawn. Works on the item's own
 * baked quads (front/back faces and the extruded side walls), so any sprite model, including generated dust icons,
 * is cropped the same way. Pure math in {@link #clip}; the rest maps it onto the game's quad types.
 */
public final class FloorCrop {
	/** The item is 16 texels over 4 bowl pixels. */
	public static final int PIXELS_TALL = 4;

	private FloorCrop() {
	}

	/** A clipped convex polygon: 4 or 5 vertices of xyz and uv (3 are padded to 4). */
	public record Poly(float[][] pos, float[][] uv) {
	}

	/** Whole bowl pixels the items have sunk after {@code progress} of {@code steps} grind clicks (0..3). */
	public static int sink(int progress, int steps) {
		return steps <= 0 ? 0 : Math.max(0, Math.min(PIXELS_TALL - 1, progress * PIXELS_TALL / steps));
	}

	/** Sprite rows still drawn for a sprite {@code rows} tall. */
	public static int visibleRows(int rows, int sink) {
		return rows - rows * sink / PIXELS_TALL;
	}

	/** Height (item space, item {@code height} tall) of the cut above the item's lowest point. */
	public static float cutHeight(float height, int sink) {
		return height * sink / PIXELS_TALL;
	}

	/** Keeps the part of a convex polygon with y >= cutY; null if nothing is left. */
	public static Poly clip(float[][] pos, float[][] uv, float cutY) {
		List<float[]> p = new ArrayList<>();
		List<float[]> t = new ArrayList<>();
		int n = pos.length;
		for (int i = 0; i < n; i++) {
			int j = (i + 1) % n;
			float[] a = pos[i];
			float[] b = pos[j];
			boolean ain = a[1] >= cutY;
			boolean bin = b[1] >= cutY;
			if (ain) {
				p.add(a);
				t.add(uv[i]);
			}
			if (ain != bin) {
				float f = (cutY - a[1]) / (b[1] - a[1]);
				p.add(new float[] {a[0] + (b[0] - a[0]) * f, cutY, a[2] + (b[2] - a[2]) * f});
				t.add(new float[] {uv[i][0] + (uv[j][0] - uv[i][0]) * f, uv[i][1] + (uv[j][1] - uv[i][1]) * f});
			}
		}
		if (p.size() < 3) {
			return null;
		}
		if (p.size() == 3) {
			p.add(p.get(2));
			t.add(t.get(2));
		}
		Poly poly = new Poly(p.toArray(new float[0][]), t.toArray(new float[0][]));
		return area(poly) < 1e-9F ? null : poly;
	}

	/** Surface area of a planar convex polygon (vertices in order). */
	public static float area(Poly poly) {
		float[][] v = poly.pos();
		double x = 0;
		double y = 0;
		double z = 0;
		for (int i = 1; i + 1 < v.length; i++) {
			float ax = v[i][0] - v[0][0];
			float ay = v[i][1] - v[0][1];
			float az = v[i][2] - v[0][2];
			float bx = v[i + 1][0] - v[0][0];
			float by = v[i + 1][1] - v[0][1];
			float bz = v[i + 1][2] - v[0][2];
			x += ay * bz - az * by;
			y += az * bx - ax * bz;
			z += ax * by - ay * bx;
		}
		return (float) (0.5 * Math.sqrt(x * x + y * y + z * z));
	}

	/** Splits a clipped polygon into game quads: one for 4 vertices, a fan of two (0-1-2-3, 0-3-4-4) for 5. */
	public static List<Poly> toQuads(Poly poly) {
		float[][] p = poly.pos();
		float[][] t = poly.uv();
		if (p.length <= 4) {
			return List.of(poly);
		}
		return List.of(
			new Poly(new float[][] {p[0], p[1], p[2], p[3]}, new float[][] {t[0], t[1], t[2], t[3]}),
			new Poly(new float[][] {p[0], p[3], p[4], p[4]}, new float[][] {t[0], t[3], t[4], t[4]}));
	}

	/**
	 * Replaces every layer's quads with copies cropped {@code sink} pixels up from the item's lowest point.
	 * Returns false (nothing changed) if a layer has no quads (a non-sprite, special-rendered model).
	 */
	public static boolean crop(ItemStackRenderState state, int sink) {
		if (sink <= 0) {
			return true;
		}
		int count = state.activeLayerCount;
		for (int i = 0; i < count; i++) {
			if (state.layers[i].quads.isEmpty()) {
				return false;
			}
		}
		for (int i = 0; i < count; i++) {
			ItemStackRenderState.LayerRenderState layer = state.layers[i];
			List<BakedQuad> all = layer.quads.all();
			float low = Float.MAX_VALUE;
			float high = -Float.MAX_VALUE;
			for (BakedQuad q : all) {
				for (int v = 0; v < 4; v++) {
					low = Math.min(low, q.position(v).y());
					high = Math.max(high, q.position(v).y());
				}
			}
			float cut = low + cutHeight(high - low, sink);
			List<BakedQuad> out = new ArrayList<>();
			for (BakedQuad q : all) {
				cropQuad(q, cut, out);
			}
			layer.setQuads(ItemQuads.split(out));
		}
		return true;
	}

	private static void cropQuad(BakedQuad q, float cut, List<BakedQuad> out) {
		float[][] pos = new float[4][];
		float[][] uv = new float[4][];
		for (int v = 0; v < 4; v++) {
			pos[v] = new float[] {q.position(v).x(), q.position(v).y(), q.position(v).z()};
			uv[v] = new float[] {UVPair.unpackU(q.packedUV(v)), UVPair.unpackV(q.packedUV(v))};
		}
		Poly poly = clip(pos, uv, cut);
		if (poly == null) {
			return;
		}
		for (Poly part : toQuads(poly)) {
			out.add(new BakedQuad(vec(part, 0), vec(part, 1), vec(part, 2), vec(part, 3),
				uvAt(part, 0), uvAt(part, 1), uvAt(part, 2), uvAt(part, 3), q.direction(), q.materialInfo()));
		}
	}

	private static Vector3f vec(Poly poly, int i) {
		return new Vector3f(poly.pos()[i][0], poly.pos()[i][1], poly.pos()[i][2]);
	}

	private static long uvAt(Poly poly, int i) {
		return UVPair.pack(poly.uv()[i][0], poly.uv()[i][1]);
	}
}
