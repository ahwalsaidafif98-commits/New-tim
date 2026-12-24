package io.github.mackle449.trimsgalore.client.render.design;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.LruCache;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * The generated base textures of drawn designs: {@link DesignShader} output per (cells of one layer, layer), held as
 * ARGB grayscale pixels and named by a synthetic id ({@code trimsgalore:design/<n>}). Every downstream key
 * ({@code CustomTrimTextureCache} palette, overlay, lava keys) names its base by id, and the cache reads a design id's
 * pixels from here instead of resources, so palettes, pulsing, twinkling and magmatic run unchanged on a design.
 *
 * <p>Keyed by the layer's cell contents (value equality), so equal designs share one base. Byte-bounded
 * ({@link CustomTrimTextureCache#DEFAULT_MAX_BYTES}, {@code width * height * 4} each) and cleared on reload. Callers
 * must call {@link #base} each time they build a key (as the mixin does each frame): an evicted base gets a new id
 * and is regenerated, and keys still holding the old id just age out of the texture cache. Render thread only.
 */
public final class DesignTextureCache {
	private static final DesignTextureCache SHARED = new DesignTextureCache(CustomTrimTextureCache.DEFAULT_MAX_BYTES);

	private record BaseKey(Cells cells, int layer) {
	}

	private record Base(Identifier id, int[] pixels) {
	}

	private final LruCache<BaseKey, Base> bases;
	private final Map<Identifier, int[]> byId = new HashMap<>();
	private int nextId;

	public DesignTextureCache(long maxBytes) {
		this.bases = new LruCache<>(maxBytes, b -> (long) b.pixels().length * 4, b -> byId.remove(b.id()));
	}

	public static DesignTextureCache shared() {
		return SHARED;
	}

	/** The base texture id for one layer of a design part (generating the shaded pixels on first use). */
	public Identifier base(TrimDesign design, int layer) {
		return base(design.layer(layer), layer);
	}

	/**
	 * The base for one layer's cells: exactly the design's drawn cells, whatever armor wears it (like a vanilla
	 * pattern texture, which is never clipped to the armor's own texture).
	 */
	public Identifier base(Cells cells, int layer) {
		Base base = bases.getOrCreate(new BaseKey(cells, layer),
			k -> new Base(TrimsGalore.id("design/" + nextId++), DesignShader.shade(cells, layer)));
		byId.put(base.id(), base.pixels());
		return base.id();
	}

	/** The pixels (64x32 ARGB) of a generated base id; empty for any other id or one evicted or cleared since. */
	public Optional<int[]> pixels(Identifier id) {
		return Optional.ofNullable(byId.get(id));
	}

	public int size() {
		return bases.size();
	}

	public long bytes() {
		return bases.weight();
	}

	/** Forgets every generated base (resource reload). */
	public void clear() {
		bases.clear();
		byId.clear();
	}
}
