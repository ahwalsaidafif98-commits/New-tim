package io.github.mackle449.trimsgalore.client.render.voided;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class TrimTexelMeshTest {
	/** A 4x2 texture: texels (1,0), (2,0) and (3,1) opaque. */
	private static final TrimTexelMesh.Mask MASK = new TrimTexelMesh.Mask(4, 2,
		new boolean[] {false, true, true, false, false, false, false, true});

	/** A face at z = 5 facing +z, spanning x 0-8, y 0-4, mapped to the whole texture (u along x, v along y). */
	private static TrimTexelMesh.Face front() {
		return new TrimTexelMesh.Face(
			new float[] {0, 0, 5, 8, 0, 5, 8, 4, 5, 0, 4, 5},
			new float[] {0, 0, 1, 0, 1, 1, 0, 1}, 0, 0, 1);
	}

	@Test
	void oneQuadPerOpaqueTexelInsideItsFace() {
		float[] mesh = TrimTexelMesh.build(List.of(front()), MASK, 0f);
		assertEquals(3, TrimTexelMesh.quadCount(mesh));
		for (int i = 0; i < mesh.length; i += 3) {
			assertTrue(mesh[i] >= 0 && mesh[i] <= 8 && mesh[i + 1] >= 0 && mesh[i + 1] <= 4, "corner outside the face");
			assertEquals(5f, mesh[i + 2], 1e-6f);
		}
		// Texel (1,0) covers x 2-4, y 0-2; corners keep the face's winding (u0v0, u1v0, u1v1, u0v1).
		float[] first = java.util.Arrays.copyOf(mesh, 12);
		assertArrayEquals(new float[] {2, 0, 5, 4, 0, 5, 4, 2, 5, 2, 2, 5}, first);
	}

	@Test
	void normalOffsetPushesQuadsOut() {
		float[] mesh = TrimTexelMesh.build(List.of(front()), MASK, 0.25f);
		for (int i = 2; i < mesh.length; i += 3) {
			assertEquals(5.25f, mesh[i], 1e-6f);
		}
	}

	@Test
	void mirroredFaceMapsByUvNotByVertexOrder() {
		// Same face with u running right-to-left (a mirrored cube face): texel (1,0) lands at x 4-6.
		TrimTexelMesh.Face mirrored = new TrimTexelMesh.Face(
			new float[] {0, 0, 5, 8, 0, 5, 8, 4, 5, 0, 4, 5},
			new float[] {1, 0, 0, 0, 0, 1, 1, 1}, 0, 0, 1);
		float[] mesh = TrimTexelMesh.build(List.of(mirrored), MASK, 0f);
		assertEquals(3, TrimTexelMesh.quadCount(mesh));
		float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
		for (int i = 0; i < 12; i += 3) {
			minX = Math.min(minX, mesh[i]);
			maxX = Math.max(maxX, mesh[i]);
		}
		assertEquals(4f, minX, 1e-6f);
		assertEquals(6f, maxX, 1e-6f);
	}

	@Test
	void texelsOutsideTheFaceRectangleAreSkipped() {
		// A face covering only the left half of the texture (u 0-0.5): just texel (1,0).
		TrimTexelMesh.Face half = new TrimTexelMesh.Face(
			new float[] {0, 0, 5, 4, 0, 5, 4, 4, 5, 0, 4, 5},
			new float[] {0, 0, 0.5f, 0, 0.5f, 1, 0, 1}, 0, 0, 1);
		assertEquals(1, TrimTexelMesh.quadCount(TrimTexelMesh.build(List.of(half), MASK, 0f)));
		// A face with no UV area adds nothing.
		TrimTexelMesh.Face flat = new TrimTexelMesh.Face(new float[12], new float[8], 0, 0, 1);
		assertEquals(0, TrimTexelMesh.quadCount(TrimTexelMesh.build(List.of(flat), MASK, 0f)));
	}

	@Test
	void itemSlabHasFrontBackAndOpenEdges() {
		float[] mesh = TrimTexelMesh.itemSlab(MASK, 0.4f, 0.6f);
		// 3 texels x (front + back) + edges: (1,0)+(2,0) share one edge: 6 outer edges; (3,1): 4 edges.
		assertEquals(3 * 2 + 6 + 4, TrimTexelMesh.quadCount(mesh));
		for (int i = 0; i < mesh.length; i += 3) {
			assertTrue(mesh[i] >= 0 && mesh[i] <= 1 && mesh[i + 1] >= 0 && mesh[i + 1] <= 1);
			assertTrue(mesh[i + 2] >= 0.4f - 1e-6f && mesh[i + 2] <= 0.6f + 1e-6f);
		}
		// Texture row 0 is the top of the item: texel (1,0)'s front quad spans y 0.5-1.
		assertArrayEquals(new float[] {0.25f, 0.5f, 0.6f, 0.5f, 0.5f, 0.6f, 0.5f, 1f, 0.6f, 0.25f, 1f, 0.6f},
			java.util.Arrays.copyOf(mesh, 12));
	}

	private static void assertArrayEquals(float[] expected, float[] actual) {
		org.junit.jupiter.api.Assertions.assertArrayEquals(expected, actual, 1e-6f);
	}
}
