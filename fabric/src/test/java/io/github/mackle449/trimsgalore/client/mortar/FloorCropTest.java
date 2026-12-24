package io.github.mackle449.trimsgalore.client.mortar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FloorCropTest {
	@Test
	void sinkIsWholePixelsCappedAtThree() {
		assertEquals(0, FloorCrop.sink(0, 16));
		assertEquals(0, FloorCrop.sink(3, 16));
		assertEquals(1, FloorCrop.sink(4, 16));
		assertEquals(2, FloorCrop.sink(8, 16));
		assertEquals(3, FloorCrop.sink(12, 16));
		assertEquals(3, FloorCrop.sink(16, 16));
		assertEquals(0, FloorCrop.sink(5, 0));
	}

	@Test
	void visibleRowsPerSinkStep() {
		assertEquals(16, FloorCrop.visibleRows(16, 0));
		assertEquals(12, FloorCrop.visibleRows(16, 1));
		assertEquals(8, FloorCrop.visibleRows(16, 2));
		assertEquals(4, FloorCrop.visibleRows(16, 3));
		assertEquals(0.5F, FloorCrop.cutHeight(1.0F, 2));
	}

	/** A front face 1 tall: v 0 at the top (y 1), v 1 at the bottom (y 0), like a sprite quad. */
	@Test
	void frontFaceKeepsTheTopRowsAndTrimsV() {
		float[][] pos = {{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {0, 1, 0}};
		float[][] uv = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
		for (int sink = 1; sink <= 3; sink++) {
			float cut = FloorCrop.cutHeight(1.0F, sink);
			FloorCrop.Poly poly = FloorCrop.clip(pos, uv, cut);
			assertNotNull(poly);
			float maxV = 0;
			for (int i = 0; i < 4; i++) {
				assertTrue(poly.pos()[i][1] >= cut - 1e-6F);
				assertEquals(1.0F - poly.pos()[i][1], poly.uv()[i][1], 1e-6F);
				maxV = Math.max(maxV, poly.uv()[i][1]);
			}
			assertEquals(FloorCrop.visibleRows(16, sink) / 16.0F, maxV, 1e-6F);
		}
	}

	@Test
	void sideWallsAreClippedOrDroppedWhole() {
		float[][] low = {{0, 0, 0}, {0, 0, 1}, {0, 0.25F, 1}, {0, 0.25F, 0}};
		float[][] uv = {{0, 1}, {1, 1}, {1, 0.75F}, {0, 0.75F}};
		assertNull(FloorCrop.clip(low, uv, 0.5F));
		float[][] up = {{0, 0.75F, 0}, {1, 0.75F, 0}, {1, 0.75F, 1}, {0, 0.75F, 1}};
		FloorCrop.Poly kept = FloorCrop.clip(up, new float[][] {{0, 0}, {1, 0}, {1, 1}, {0, 1}}, 0.5F);
		assertNotNull(kept);
		assertEquals(4, kept.pos().length);
	}

	/** A tilted quad with one corner below the cut: five vertices, two quads, same area as the clip. */
	@Test
	void rotatedQuadClippedToFiveVerticesSplitsIntoTwoQuads() {
		float[][] pos = {{0, 0, 0}, {1, 0.5F, 0}, {1, 1.5F, 0}, {0, 1, 0}};
		float[][] uv = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
		FloorCrop.Poly poly = FloorCrop.clip(pos, uv, 0.25F);
		assertNotNull(poly);
		assertEquals(5, poly.pos().length);
		java.util.List<FloorCrop.Poly> quads = FloorCrop.toQuads(poly);
		assertEquals(2, quads.size());
		float sum = 0;
		for (FloorCrop.Poly q : quads) {
			assertEquals(4, q.pos().length);
			sum += FloorCrop.area(q);
		}
		assertEquals(FloorCrop.area(poly), sum, 1e-6F);
		// full area 1.0 * ~1 minus the cut corner triangle (0.25 x 0.125 / 2... computed exactly by the clip)
		assertTrue(sum > 0.9F && sum < 1.1F);
	}

	@Test
	void zeroAreaResultIsDropped() {
		float[][] wall = {{0, 0, 0}, {0, 0, 1}, {0, 0.5F, 1}, {0, 0.5F, 0}};
		float[][] uv = {{0, 1}, {1, 1}, {1, 0.5F}, {0, 0.5F}};
		assertNull(FloorCrop.clip(wall, uv, 0.5F));
	}
}
