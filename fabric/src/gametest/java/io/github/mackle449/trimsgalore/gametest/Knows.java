package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;

/** Test players with a set knowledge level; the knowledge gates are on unless a test turns them off. */
final class Knows {
	private Knows() {
	}

	/** A mock player who knows every pattern (nothing is gated for them). */
	static ServerPlayer player(GameTestHelper helper) {
		return player(helper, 100);
	}

	/** A survival mock player at {@code level} (mock players start in creative, which has full knowledge). */
	static ServerPlayer player(GameTestHelper helper, int level) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		Knowledge.setLevel(player, level);
		return player;
	}
}
