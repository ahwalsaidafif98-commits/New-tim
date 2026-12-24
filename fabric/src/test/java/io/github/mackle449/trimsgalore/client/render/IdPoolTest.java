package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class IdPoolTest {
	@Test
	void reusesSmallestReleasedId() {
		IdPool pool = new IdPool();
		assertEquals(0, pool.acquire());
		assertEquals(1, pool.acquire());
		assertEquals(2, pool.acquire());
		pool.release(1);
		assertEquals(1, pool.acquire());
		assertEquals(3, pool.acquire());
		assertEquals(4, pool.inUse());
	}

	@Test
	void staysBoundedUnderChurnLikeAnLruCache() {
		IdPool pool = new IdPool();
		java.util.ArrayDeque<Integer> live = new java.util.ArrayDeque<>();
		for (int i = 0; i < 10_000; i++) {
			live.add(pool.acquire());
			if (live.size() > 8) {
				pool.release(live.poll());
			}
		}
		live.forEach(id -> assertEquals(true, id < 9, "id " + id));
	}

	@Test
	void doubleReleaseFails() {
		IdPool pool = new IdPool();
		int id = pool.acquire();
		pool.release(id);
		assertThrows(IllegalStateException.class, () -> pool.release(id));
	}
}
