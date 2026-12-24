package io.github.mackle449.trimsgalore.knowledge;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * The knowledge gate: what level a block or a styled dust needs, and the refusal feedback (action bar
 * "Needs knowledge N" plus a soft fail sound). Levels come from {@link KnowledgeLevels}; missing = 0 = ungated.
 * Crafting and smithing recipes are never gated (user, 2026-11-28).
 */
public final class KnowledgeGate {
	public static final Identifier TRIMMING_STATION = TrimsGalore.id("trimming_station");
	/** The Dust Tuner block's gate id (see {@code knowledge_levels.json}). */
	public static final Identifier DUST_TUNER = TrimsGalore.id("dust_tuner");

	/** At most one refusal message + sound per player per this many ticks. */
	private static final int REFUSAL_COOLDOWN_TICKS = 20;
	private static final Map<UUID, Long> LAST_REFUSAL = new ConcurrentHashMap<>();

	private KnowledgeGate() {
	}

	/** Level for dust: its style, glow and (no composition) special. */
	public static int dustLevel(ItemStack dust) {
		KnowledgeLevels levels = KnowledgeLevels.current();
		TrimStyleComponent style = dust.get(TrimsGaloreComponents.STYLE.get());
		int needed = 0;
		if (style != null) {
			needed = style.style().isPresent() ? levels.styleLevel() : 0;
			if (style.glow()) {
				needed = Math.max(needed, levels.glowLevel());
			}
		}
		if (io.github.mackle449.trimsgalore.trim.TunedDust.isSpecial(dust)) { // incl. a special dust modified at the tuner
			needed = Math.max(needed, levels.specialLevel());
		}
		return needed;
	}

	/** True if {@code player} may use something needing {@code needed}; else shows the refusal and returns false. */
	public static boolean allow(ServerPlayer player, int needed) {
		if (Knowledge.has(player, needed)) {
			return true;
		}
		long now = player.level().getGameTime();
		Long last = LAST_REFUSAL.get(player.getUUID());
		if (last != null && now - last >= 0 && now - last < REFUSAL_COOLDOWN_TICKS) {
			return false; // repeated clicks
		}
		LAST_REFUSAL.put(player.getUUID(), now);
		player.sendOverlayMessage(Component.translatable("trimsgalore.knowledge.needed", needed));
		player.connection.send(new ClientboundSoundPacket(Holder.direct(SoundEvents.DISPENSER_FAIL), SoundSource.PLAYERS,
			player.getX(), player.getY(), player.getZ(), 0.5F, 0.8F, player.getRandom().nextLong()));
		return false;
	}

	/** A block or feature gated by {@code trimsgalore:knowledge_levels} {@code features}. */
	public static boolean allowFeature(ServerPlayer player, Identifier feature) {
		return allow(player, KnowledgeLevels.current().feature(feature));
	}

	/** Forgets a player's refusal cooldown (on disconnect). */
	public static void forget(ServerPlayer player) {
		LAST_REFUSAL.remove(player.getUUID());
	}
}
