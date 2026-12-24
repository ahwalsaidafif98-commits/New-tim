package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class LruCacheTest {
	@Test
	void neverExceedsBoundAndEvictsLeastRecentlyUsed() {
		List<String> released = new ArrayList<>();
		LruCache<Integer, String> cache = new LruCache<>(3, released::add);
		for (int i = 0; i < 3; i++) {
			cache.getOrCreate(i, k -> "v" + k);
		}
		cache.getOrCreate(0, k -> "never"); // touch 0: LRU order is now 1, 2, 0
		cache.getOrCreate(3, k -> "v" + k);
		assertEquals(3, cache.size());
		assertEquals(List.of("v1"), released);
		cache.getOrCreate(4, k -> "v" + k);
		assertEquals(List.of("v1", "v2"), released);
		for (int i = 5; i < 50; i++) {
			cache.getOrCreate(i, k -> "v" + k);
			assertEquals(3, cache.size());
		}
		assertEquals(47, released.size());
	}

	@Test
	void hitDoesNotRebuild() {
		LruCache<String, String> cache = new LruCache<>(2, v -> { });
		cache.getOrCreate("a", k -> "first");
		assertEquals("first", cache.getOrCreate("a", k -> "second"));
	}

	@Test
	void clearReleasesEverything() {
		List<String> released = new ArrayList<>();
		LruCache<Integer, String> cache = new LruCache<>(5, released::add);
		cache.getOrCreate(1, k -> "a");
		cache.getOrCreate(2, k -> "b");
		cache.clear();
		assertEquals(0, cache.size());
		assertEquals(List.of("a", "b"), released);
	}

	@Test
	void nullFactoryResultIsNotStored() {
		LruCache<Integer, String> cache = new LruCache<>(2, v -> { });
		assertNull(cache.getOrCreate(1, k -> null));
		assertEquals(0, cache.size());
	}

	@Test
	void rejectsNonPositiveBound() {
		assertThrows(IllegalArgumentException.class, () -> new LruCache<Integer, Integer>(0, v -> { }));
	}

	@Test
	void failingKeyIsBuiltOnceUntilCleared() {
		LruCache<Integer, String> cache = new LruCache<>(2, v -> { });
		int[] calls = {0};
		for (int i = 0; i < 5; i++) {
			assertNull(cache.getOrCreate(1, k -> {
				calls[0]++;
				return null;
			}));
		}
		assertEquals(1, calls[0]);
		cache.clear();
		cache.getOrCreate(1, k -> {
			calls[0]++;
			return null;
		});
		assertEquals(2, calls[0]);
	}

	@Test
	void failingKeyIsRetriedAfterTheDelayAndThenKept() {
		long[] now = {1000};
		LruCache<Integer, String> cache = new LruCache<>(2, v -> 1L, v -> { }, () -> now[0], 10);
		int[] calls = {0};
		for (long t : new long[] {1000, 1005, 1009}) {
			now[0] = t;
			assertNull(cache.getOrCreate(1, k -> {
				calls[0]++;
				return null;
			}));
		}
		assertEquals(1, calls[0]);
		now[0] = 1010;
		assertEquals("built", cache.getOrCreate(1, k -> "built"));
		now[0] = 1011;
		assertEquals("built", cache.getOrCreate(1, k -> "again"));
	}

	/** A texture-like value: its weight is its byte size (w * h * 4). */
	private record Tex(String name, int width, int height) {
		long bytes() {
			return (long) width * height * 4;
		}
	}

	@Test
	void byteBoundEvictsLeastRecentlyUsedUntilUnderBudget() {
		List<String> released = new ArrayList<>();
		long budget = 3 * 1024; // three 16x16 frames
		LruCache<String, Tex> cache = new LruCache<>(budget, Tex::bytes, t -> released.add(t.name()));
		cache.getOrCreate("a", k -> new Tex(k, 16, 16));
		cache.getOrCreate("b", k -> new Tex(k, 16, 16));
		cache.getOrCreate("c", k -> new Tex(k, 16, 16));
		assertEquals(3 * 1024, cache.weight());
		assertEquals(List.of(), released);
		cache.getOrCreate("a", k -> null); // touch a: LRU order b, c, a
		cache.getOrCreate("big", k -> new Tex(k, 32, 16)); // 2 KiB: b and c must go
		assertEquals(List.of("b", "c"), released);
		assertEquals(3 * 1024, cache.weight());
		assertEquals(2, cache.size());
		for (int i = 0; i < 500; i++) { // many frames: never above budget
			cache.getOrCreate("f" + i, k -> new Tex(k, 16, 16));
			assertTrue(cache.weight() <= budget, "weight " + cache.weight() + " after frame " + i);
		}
		assertEquals(3, cache.size());
		cache.clear();
		assertEquals(0, cache.weight());
		assertEquals(0, cache.size());
	}

	@Test
	void entryHeavierThanBudgetIsKeptAlone() {
		List<String> released = new ArrayList<>();
		LruCache<String, Tex> cache = new LruCache<>(1024, Tex::bytes, t -> released.add(t.name()));
		cache.getOrCreate("small", k -> new Tex(k, 16, 16));
		Tex huge = cache.getOrCreate("huge", k -> new Tex(k, 64, 64));
		assertEquals("huge", huge.name());
		assertEquals(List.of("small"), released);
		assertEquals(64 * 64 * 4, cache.weight());
		cache.getOrCreate("next", k -> new Tex(k, 16, 16));
		assertEquals(List.of("small", "huge"), released);
		assertEquals(1024, cache.weight());
	}

	@Test
	void countBoundIsWeightOne() {
		LruCache<Integer, String> cache = new LruCache<>(4, v -> { });
		for (int i = 0; i < 10; i++) {
			cache.getOrCreate(i, k -> "v" + k);
		}
		assertEquals(4, cache.weight());
		assertEquals(4, cache.maxEntries());
	}
}
