package io.github.mackle449.trimsgalore.client.station;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Where one texel of a model's texture lands on the model: every cube face whose UV rectangle contains it (mirrored
 * parts sample the same UVs, so an arm texel lands on both arms), as the texel's four corners on that face.
 * The station's 3D view outlines these for the net cell under the mouse. No game state: the model's own cubes and the
 * pose it is drawn with.
 */
public final class TexelFaces {
	/** UV comparisons in texels (UVs are stored as fractions of the texture size). */
	private static final float EPS = 1.0e-3f;

	/**
	 * One face showing the texel: its corners at (x, y), (x+1, y), (x+1, y+1), (x, y+1) in texture space, and the face's
	 * outward normal, all in the pose's space; {@code part} is the model part path ({@code /left_arm}).
	 */
	public record Hit(String part, Vector3f[] corners, Vector3f normal) {
		public Vector3f center() {
			return new Vector3f(corners[0]).add(corners[1]).add(corners[2]).add(corners[3]).mul(0.25f);
		}
	}

	private TexelFaces() {
	}

	/**
	 * Every visible face of {@code root} (posed by {@code pose}, then each part's own pose, as {@link ModelPart#render}
	 * does) that samples texel ({@code x}, {@code y}) of a {@code texW} x {@code texH} texture.
	 */
	public static List<Hit> find(ModelPart root, PoseStack pose, int texW, int texH, int x, int y) {
		List<Hit> out = new ArrayList<>();
		root.visit(pose, (p, path, index, cube) -> {
			if (!drawn(root, path)) {
				return;
			}
			Matrix4f matrix = p.pose();
			for (ModelPart.Polygon polygon : cube.polygons) {
				Vector3f[] corners = texelQuad(polygon.vertices(), texW, texH, x, y);
				if (corners == null) {
					continue;
				}
				for (Vector3f c : corners) {
					matrix.transformPosition(c);
				}
				out.add(new Hit(path, corners, p.transformNormal(polygon.normal(), new Vector3f())));
			}
		});
		return out;
	}

	/** True if the part at {@code path} and all its parents would draw (visible, not skipDraw). */
	private static boolean drawn(ModelPart root, String path) {
		ModelPart part = root;
		if (!part.visible) {
			return false;
		}
		for (String name : path.split("/")) {
			if (name.isEmpty()) {
				continue;
			}
			part = part.getChild(name);
			if (!part.visible) {
				return false;
			}
		}
		return !part.skipDraw;
	}

	/**
	 * The corners of texel ({@code x}, {@code y}) on one face (four vertices with UVs as fractions of
	 * {@code texW} x {@code texH}, positions in model pixels), in model units (pixels / 16), ordered (x, y), (x+1, y),
	 * (x+1, y+1), (x, y+1); null if the face's UV rectangle does not contain the texel. Faces are rectangles, so the
	 * corners interpolate linearly between the face's own UV corners.
	 */
	public static Vector3f[] texelQuad(ModelPart.Vertex[] vertices, int texW, int texH, int x, int y) {
		if (vertices.length != 4) {
			return null;
		}
		float uMin = Float.MAX_VALUE;
		float uMax = -Float.MAX_VALUE;
		float vMin = Float.MAX_VALUE;
		float vMax = -Float.MAX_VALUE;
		for (ModelPart.Vertex v : vertices) {
			uMin = Math.min(uMin, v.u() * texW);
			uMax = Math.max(uMax, v.u() * texW);
			vMin = Math.min(vMin, v.v() * texH);
			vMax = Math.max(vMax, v.v() * texH);
		}
		if (uMax - uMin < EPS || vMax - vMin < EPS || x < uMin - EPS || x + 1 > uMax + EPS || y < vMin - EPS || y + 1 > vMax + EPS) {
			return null;
		}
		Vector3f a = corner(vertices, texW, texH, uMin, vMin);
		Vector3f b = corner(vertices, texW, texH, uMax, vMin);
		Vector3f d = corner(vertices, texW, texH, uMin, vMax);
		if (a == null || b == null || d == null) {
			return null;
		}
		Vector3f du = new Vector3f(b).sub(a).div(uMax - uMin);
		Vector3f dv = new Vector3f(d).sub(a).div(vMax - vMin);
		return new Vector3f[] {
			at(a, du, dv, x - uMin, y - vMin),
			at(a, du, dv, x + 1 - uMin, y - vMin),
			at(a, du, dv, x + 1 - uMin, y + 1 - vMin),
			at(a, du, dv, x - uMin, y + 1 - vMin)};
	}

	private static Vector3f at(Vector3f a, Vector3f du, Vector3f dv, float s, float t) {
		return new Vector3f(du).mul(s).add(new Vector3f(dv).mul(t)).add(a);
	}

	/** The position (model units) of the vertex at UV ({@code u}, {@code v}) in texels. */
	private static Vector3f corner(ModelPart.Vertex[] vertices, int texW, int texH, float u, float v) {
		for (ModelPart.Vertex vertex : vertices) {
			if (Math.abs(vertex.u() * texW - u) < EPS && Math.abs(vertex.v() * texH - v) < EPS) {
				return new Vector3f(vertex.worldX(), vertex.worldY(), vertex.worldZ());
			}
		}
		return null;
	}
}
