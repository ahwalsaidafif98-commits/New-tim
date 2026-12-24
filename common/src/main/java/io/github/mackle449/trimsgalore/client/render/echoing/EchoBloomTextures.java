package io.github.mackle449.trimsgalore.client.render.echoing;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.IdPool;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;
import net.minecraft.resources.Identifier;

/**
 * Per-wearer Echoing overlay textures (specks plus that wearer's blooms), one per (entity, trim base texture,
 * palette). Only blooming wearers get one; it is repainted while blooming (every quarter tick, the ring moves 0.19
 * texel, and whenever its blooms change) and dropped once the wearer stops blooming or is no longer drawn. A dropped
 * texture closes, and its id frees, at the next {@link #releaseRetired} (the end of a tick: a submitted draw may still
 * name it). Ids come from an {@link IdPool} so the per-id render types stay bounded. Under a shader pack a blooming
 * wearer has a second texture with the blooms alone ({@code glowOnly}, the emissive pass). Render thread only.
 */
final class EchoBloomTextures {
	/** Slots not drawn for this many ticks are released. */
	private static final double UNUSED_TICKS = 20;
	/** Repaints per tick at most. */
	private static final int PAINTS_PER_TICK = 4;

	private record Key(int entity, Identifier base, TrimPalette palette, EchoingAnimation animation, EchoBlooms.Timing timing,
		boolean glowOnly) {
	}

	private static final class Slot {
		private final Identifier id;
		private final int poolId;
		private long paintedStep = Long.MIN_VALUE;
		private int paintedFrame = -1;
		private List<EchoBlooms.Bloom> paintedBlooms = List.of();
		private double lastUsed;

		private Slot(Identifier id, int poolId) {
			this.id = id;
			this.poolId = poolId;
		}
	}

	private final Map<Key, Slot> slots = new HashMap<>();
	private final List<Slot> retired = new ArrayList<>();
	private final IdPool ids = new IdPool();

	/**
	 * The wearer's overlay texture for this frame, painted from {@code blooms} at time {@code t}: specks plus blooms over
	 * {@code alpha}'s trim pixels. The returned entry has identity UVs.
	 */
	CustomTrimTextureCache.Entry texture(CustomTrimTextureCache.TextureStore textures, int entity, Identifier base,
		TrimPalette palette, EchoingAnimation animation, CustomTrimTextureCache.AlphaMask alpha, int frame, double t,
		List<EchoBlooms.Bloom> blooms, EchoBlooms.Timing timing) {
		return texture(textures, entity, base, palette, animation, alpha, frame, t, blooms, timing, false);
	}

	/** As above; {@code glowOnly} paints the blooms alone ({@link EchoingShading#paintBloomGlow}) into their own texture. */
	CustomTrimTextureCache.Entry texture(CustomTrimTextureCache.TextureStore textures, int entity, Identifier base,
		TrimPalette palette, EchoingAnimation animation, CustomTrimTextureCache.AlphaMask alpha, int frame, double t,
		List<EchoBlooms.Bloom> blooms, EchoBlooms.Timing timing, boolean glowOnly) {
		// The timing is part of the key: two pieces with different bloom speed or life never share a slot.
		Key key = new Key(entity, base, palette, animation, timing, glowOnly);
		Slot slot = slots.get(key);
		long step = (long) Math.floor(t * PAINTS_PER_TICK);
		// Repaint on a new quarter tick, sculk frame or bloom (a bloom added within the same step must show at once).
		if (slot == null || step != slot.paintedStep || frame != slot.paintedFrame || !blooms.equals(slot.paintedBlooms)) {
			int w = alpha.width();
			int h = alpha.height();
			EchoingShading.Shades shades = EchoingShading.shades(palette);
			EchoingShading.Field field = (x, y) -> EchoBlooms.field(blooms, x, y, w, h, t, timing);
			int[] pixels = glowOnly
				? EchoingShading.paintBloomGlow(alpha.alpha(), w, h, shades, animation, frame, field, timing.bloomShade())
				: EchoingShading.paintOverlay(alpha.alpha(), w, h, shades, animation, frame, field, timing.bloomShade());
			if (slot == null) {
				slot = create(textures, w, h, pixels);
				slots.put(key, slot);
			} else {
				textures.update(slot.id, pixels);
			}
			slot.paintedStep = step;
			slot.paintedFrame = frame;
			slot.paintedBlooms = List.copyOf(blooms);
		}
		slot.lastUsed = t;
		return new CustomTrimTextureCache.Entry(slot.id, (long) alpha.width() * alpha.height() * 4);
	}

	private Slot create(CustomTrimTextureCache.TextureStore textures, int width, int height, int[] pixels) {
		int poolId = ids.acquire();
		Identifier id = TrimsGalore.id("echo_bloom/" + poolId);
		try {
			textures.create(id, CustomTrimTextureCache.image(width, height, pixels));
		} catch (RuntimeException e) {
			ids.release(poolId);
			throw e;
		}
		return new Slot(id, poolId);
	}

	/** Drops slots whose wearer stopped blooming ({@code blooming} false) or that were not drawn recently. */
	void prune(double t, IntPredicate blooming) {
		Iterator<Map.Entry<Key, Slot>> it = slots.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Key, Slot> e = it.next();
			Slot slot = e.getValue();
			if (!blooming.test(e.getKey().entity()) || Math.abs(t - slot.lastUsed) > UNUSED_TICKS) {
				retired.add(slot);
				it.remove();
			}
		}
	}

	/** Drops every slot (resource reload, disconnect). */
	void clear() {
		retired.addAll(slots.values());
		slots.clear();
	}

	/** Closes the textures dropped since the last call and frees their ids. Only call between frames. */
	void releaseRetired(CustomTrimTextureCache.TextureStore textures) {
		for (Slot slot : retired) {
			textures.release(slot.id);
			ids.release(slot.poolId);
		}
		retired.clear();
	}

	/** Live per-wearer textures (for tests). */
	int size() {
		return slots.size();
	}
}
