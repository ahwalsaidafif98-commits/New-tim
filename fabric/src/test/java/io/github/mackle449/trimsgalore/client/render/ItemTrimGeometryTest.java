package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Expected values follow vanilla ItemModelGenerator.bakeSideFaces (26.3), worked by hand. */
class ItemTrimGeometryTest {
	private static final float EPS = 1e-6f;

	@Test
	void emptyMaskHasOnlyFrontAndBack() {
		List<ItemTrimGeometry.Face> faces = ItemTrimGeometry.faces(16, 16, (x, y) -> true);
		assertEquals(2, faces.size());
		assertEquals(Direction.SOUTH, faces.get(0).direction());
		assertEquals(Direction.NORTH, faces.get(1).direction());
		assertEquals(16, faces.get(1).u0(), EPS); // north face is mirrored
		assertEquals(0, faces.get(1).u1(), EPS);
	}

	@Test
	void singleOpaquePixelGetsFourSides() {
		// pixel (3, 5) in a 16x16 image
		List<ItemTrimGeometry.Face> faces = ItemTrimGeometry.faces(16, 16, (x, y) -> !(x == 3 && y == 5));
		assertEquals(6, faces.size());
		ItemTrimGeometry.Face up = find(faces, Direction.UP);
		assertVec(new Vector3f(3, 11, 7.5f), up.from());
		assertVec(new Vector3f(4, 11, 8.5f), up.to());
		assertEquals(3.1f, up.u0(), EPS);
		assertEquals(5.1f, up.v0(), EPS);
		assertEquals(3.9f, up.u1(), EPS);
		assertEquals(5.9f, up.v1(), EPS);

		ItemTrimGeometry.Face down = find(faces, Direction.DOWN);
		assertVec(new Vector3f(3, 10, 7.5f), down.from());
		assertVec(new Vector3f(4, 10, 8.5f), down.to());

		ItemTrimGeometry.Face east = find(faces, Direction.EAST); // vanilla LEFT
		assertVec(new Vector3f(3, 11, 7.5f), east.from());
		assertVec(new Vector3f(3, 10, 8.5f), east.to());
		assertEquals(5.9f, east.v0(), EPS); // vertical sides flip v
		assertEquals(5.1f, east.v1(), EPS);

		ItemTrimGeometry.Face west = find(faces, Direction.WEST); // vanilla RIGHT
		assertVec(new Vector3f(4, 11, 7.5f), west.from());
		assertVec(new Vector3f(4, 10, 8.5f), west.to());
	}

	@Test
	void adjacentOpaquePixelsShareNoInnerFaces() {
		List<ItemTrimGeometry.Face> faces = ItemTrimGeometry.faces(16, 16, (x, y) -> !(y == 0 && (x == 0 || x == 1)));
		// 2 big faces + 2 up + 2 down + 1 left + 1 right
		assertEquals(8, faces.size());
	}

	@Test
	void scalesForHigherResolutionTextures() {
		List<ItemTrimGeometry.Face> faces = ItemTrimGeometry.faces(32, 32, (x, y) -> !(x == 0 && y == 0));
		ItemTrimGeometry.Face up = find(faces, Direction.UP);
		assertVec(new Vector3f(0, 16, 7.5f), up.from());
		assertVec(new Vector3f(0.5f, 16, 8.5f), up.to());
		assertEquals(0.05f, up.u0(), EPS);
		assertEquals(0.45f, up.u1(), EPS);
	}

	private static ItemTrimGeometry.Face find(List<ItemTrimGeometry.Face> faces, Direction direction) {
		return faces.stream().skip(2).filter(f -> f.direction() == direction).findFirst().orElseThrow();
	}

	private static void assertVec(Vector3f expected, org.joml.Vector3fc actual) {
		assertEquals(expected.x, actual.x(), EPS, "x");
		assertEquals(expected.y, actual.y(), EPS, "y");
		assertEquals(expected.z, actual.z(), EPS, "z");
	}
}
