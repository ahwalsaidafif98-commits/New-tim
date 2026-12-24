package io.github.mackle449.trimsgalore.station;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.TrimsGaloreSounds;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Server side of the station's Write button. A write is accepted only if the player has a station menu open, the
 * input holds a blank or a written template, the output is empty, the player's write cooldown is clear and the design
 * passes {@link TrimDesign#validate()}. Then one input template is consumed (writing onto a written one rewrites it)
 * and a new written template carrying the design goes in the output. Any failure changes nothing and is logged once per player and reason (so spam cannot flood the log).
 *
 * <p>The cooldown is one accepted write per {@link #COOLDOWN_TICKS} server ticks per player; rejected attempts do not
 * restart it. Elapsed time is measured on the caller's tick counter (negative elapsed, from a restarted server, counts
 * as clear). Per-player state is dropped on disconnect.
 */
public final class DesignWriter {
	/** One second of server ticks. */
	public static final int COOLDOWN_TICKS = 20;

	public enum Result {
		WRITTEN,
		/** The player has no trimming station menu open. */
		NOT_OPEN,
		/** The input slot holds no blank or written template. */
		NO_TEMPLATE,
		OUTPUT_FULL,
		COOLDOWN,
		/** The design failed {@link TrimDesign#validate()}. */
		INVALID
	}

	private static final Map<UUID, Integer> LAST_WRITE = new HashMap<>();
	/** Written designs per player this session (the N of "Design N"); kept past disconnect so names do not repeat. */
	private static final Map<UUID, Integer> WRITES = new HashMap<>();
	private static final Set<String> LOGGED = new HashSet<>();

	private DesignWriter() {
	}

	/** The name given to an unnamed design: "Design {@code n}". */
	public static String defaultName(int n) {
		return "Design " + n;
	}

	/** Handles one Write; {@code tick} is the server's tick count. Returns what happened (and logs a rejection once). */
	public static Result handle(ServerPlayer player, TrimDesign design, int tick) {
		Result result = check(player, design, tick);
		if (result == Result.WRITTEN) {
			TrimmingStationMenu menu = (TrimmingStationMenu) player.containerMenu;
			ItemStack templates = menu.getInput();
			templates.shrink(1);
			menu.setInput(templates.isEmpty() ? ItemStack.EMPTY : templates);
			ItemStack written = new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get());
			TrimDesign clean = design.withCleanName();
			if (clean.name().isEmpty()) {
				clean = new TrimDesign(Optional.of(defaultName(WRITES.merge(player.getUUID(), 1, Integer::sum))),
					clean.layer1(), clean.layer2());
			}
			written.set(TrimsGaloreComponents.DESIGN.get(), clean);
			menu.setOutput(written);
			LAST_WRITE.put(player.getUUID(), tick);
			io.github.mackle449.trimsgalore.advancement.TrimsGaloreTriggers.WRITE_DESIGN.get().trigger(player);
			menu.pos().ifPresent(pos -> TrimsGaloreSounds.playAt(player.level(), pos, TrimsGaloreSounds.STATION_WRITE.get()));
		} else if (LOGGED.add(player.getUUID() + "/" + result)) {
			TrimsGalore.LOGGER.warn("Rejected trimming station write from {}: {} (further rejections of this kind are not logged)",
				player.getGameProfile().name(), result);
		}
		return result;
	}

	private static Result check(ServerPlayer player, TrimDesign design, int tick) {
		// An open menu is a valid one: the server closes menus whose block is gone or out of reach every tick.
		if (!(player.containerMenu instanceof TrimmingStationMenu menu)) {
			return Result.NOT_OPEN;
		}
		if (!TrimmingStationMenu.isInput(menu.getInput())) {
			return Result.NO_TEMPLATE;
		}
		if (!menu.getOutput().isEmpty()) {
			return Result.OUTPUT_FULL;
		}
		Integer last = LAST_WRITE.get(player.getUUID());
		if (last != null && tick - last >= 0 && tick - last < COOLDOWN_TICKS) {
			return Result.COOLDOWN;
		}
		return design.validate().isError() ? Result.INVALID : Result.WRITTEN;
	}

	/** Forgets a player's cooldown and logged rejections (on disconnect). */
	public static void forget(UUID player) {
		LAST_WRITE.remove(player);
		LOGGED.removeIf(key -> key.startsWith(player + "/"));
	}
}
