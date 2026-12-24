package io.github.mackle449.trimsgalore.client.render;

import java.util.BitSet;

/**
 * Hands out the smallest free non-negative int and takes ids back. The custom trim cache names its textures
 * {@code custom_trim/<id>} from this pool so the set of texture ids stays bounded by the cache size: vanilla
 * memoizes render types per texture id forever ({@code RenderTypes.itemCutout} etc.), so fresh ids per entry
 * would leak. Pure Java and not thread-safe (render thread only).
 */
public final class IdPool {
	private final BitSet used = new BitSet();

	public int acquire() {
		int id = used.nextClearBit(0);
		used.set(id);
		return id;
	}

	public void release(int id) {
		if (!used.get(id)) {
			throw new IllegalStateException("id " + id + " is not in use");
		}
		used.clear(id);
	}

	public int inUse() {
		return used.cardinality();
	}
}
