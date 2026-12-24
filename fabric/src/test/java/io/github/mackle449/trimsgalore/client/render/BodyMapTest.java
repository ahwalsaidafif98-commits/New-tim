package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BodyMapTest {
	@Test
	void bodyYTableSpotValues() {
		assertEquals(0, BodyMap.bodyY(10, 0, 64)); // head top
		assertEquals(8, BodyMap.bodyY(20, 0, 64)); // head bottom
		assertEquals(4, BodyMap.bodyY(10, 12, 64)); // head front
		assertEquals(25, BodyMap.bodyY(4, 25, 64)); // leg
		assertEquals(20, BodyMap.bodyY(5, 17, 64)); // leg top
		assertEquals(32, BodyMap.bodyY(9, 17, 64)); // leg bottom (sole)
		assertEquals(8, BodyMap.bodyY(22, 18, 64)); // body top
		assertEquals(20, BodyMap.bodyY(30, 18, 64)); // body bottom
		assertEquals(8, BodyMap.bodyY(45, 17, 64)); // arm top
		assertEquals(19, BodyMap.bodyY(25, 31, 64)); // body front, lowest row
		assertEquals(10, BodyMap.bodyY(3, 5, 16)); // icon: rows stretched
	}

	@Test
	void bodyXTableSpotValues() {
		assertEquals(0, BodyMap.bodyX(12, 3, 64));
		assertEquals(1.5, BodyMap.bodyX(10, 10, 64));
		assertEquals(2.5, BodyMap.bodyX(30, 10, 64));
		assertEquals(4, BodyMap.bodyX(2, 10, 64));
		assertEquals(2, BodyMap.bodyX(5, 17, 64));
		assertEquals(0, BodyMap.bodyX(25, 17, 64));
		assertEquals(6, BodyMap.bodyX(45, 17, 64));
		assertEquals(4, BodyMap.bodyX(1, 25, 64));
		assertEquals(1.5, BodyMap.bodyX(5, 25, 64));
		assertEquals(0, BodyMap.bodyX(9, 25, 64));
		assertEquals(2.5, BodyMap.bodyX(13, 25, 64));
		assertEquals(2.5, BodyMap.bodyX(21, 25, 64));
		assertEquals(4, BodyMap.bodyX(29, 25, 64));
		assertEquals(0.5, BodyMap.bodyX(35, 25, 64));
		assertEquals(4, BodyMap.bodyX(41, 25, 64));
		assertEquals(5.5, BodyMap.bodyX(45, 25, 64));
		assertEquals(8, BodyMap.bodyX(50, 25, 64));
		assertEquals(5.5, BodyMap.bodyX(54, 25, 64));
		assertEquals(4.5, BodyMap.bodyX(3, 9, 16));
	}
}
