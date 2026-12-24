package io.github.mackle449.trimsgalore.platform;

import net.minecraft.world.entity.player.Player;

/** A value stored on each player; see {@link PlayerDataHooks#create}. */
public interface PlayerData<T> {
	/** The stored value or the empty value; works on client players for synced data. */
	T get(Player player);

	/** Stores the value (server side) and syncs it to the owning player. */
	void set(Player player, T value);
}
