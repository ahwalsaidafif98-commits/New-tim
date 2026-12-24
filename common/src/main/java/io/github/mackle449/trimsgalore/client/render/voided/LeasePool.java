package io.github.mackle449.trimsgalore.client.render.voided;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Hands out small reusable ids by key without churning when more keys are in use than planned: up to {@code soft} ids
 * are made freely; past that the least recently used id is taken over only if it has been idle for {@code idleTicks}
 * ticks, otherwise a new one is made, up to {@code hard} (where the least recently used is taken over regardless).
 * Keys all in use every frame therefore each keep their id. Pure; render thread only.
 */
final class LeasePool<K> {
	/** {@code write}: the id is new for this key, so whatever it holds must be written. */
	record Lease(int id, boolean write) {
	}

	private static final class Slot {
		private final int id;
		private long used;

		private Slot(int id) {
			this.id = id;
		}
	}

	private final int soft;
	private final int hard;
	private final long idleTicks;
	private final Map<K, Slot> slots = new LinkedHashMap<>(16, 0.75f, true);
	private long now;

	LeasePool(int soft, int hard, long idleTicks) {
		if (soft < 1 || hard < soft) {
			throw new IllegalArgumentException("need 1 <= soft <= hard, got " + soft + ", " + hard);
		}
		this.soft = soft;
		this.hard = hard;
		this.idleTicks = idleTicks;
	}

	Lease lease(K key) {
		Slot known = slots.get(key);
		if (known != null) {
			known.used = now;
			return new Lease(known.id, false);
		}
		Slot slot = null;
		if (slots.size() >= soft) {
			Iterator<Slot> eldest = slots.values().iterator();
			Slot candidate = eldest.next();
			if (now - candidate.used >= idleTicks || slots.size() >= hard) {
				eldest.remove();
				slot = candidate;
			}
		}
		if (slot == null) {
			slot = new Slot(slots.size()); // ids stay 0..size-1: one is only freed to be taken over at once
		}
		slot.used = now;
		slots.put(key, slot);
		return new Lease(slot.id, true);
	}

	void tick() {
		now++;
	}

	/** Ids made so far. */
	int size() {
		return slots.size();
	}
}
