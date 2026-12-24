package io.github.mackle449.trimsgalore.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeData;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.equipment.trim.TrimPattern;

/** {@code /trimsgalore knowledge get|set <n>|record <pattern>|reset [player]} (op level 2), for testing the gate. */
final class KnowledgeCommand {
	private KnowledgeCommand() {
	}

	static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
		dispatcher.register(Commands.literal("trimsgalore")
			.then(Commands.literal("knowledge")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("get").executes(c -> get(c.getSource())))
				.then(Commands.literal("set").then(Commands.argument("n", IntegerArgumentType.integer(0))
					.executes(c -> set(c.getSource(), IntegerArgumentType.getInteger(c, "n")))))
				.then(Commands.literal("record").then(Commands.argument("pattern", ResourceArgument.resource(context, Registries.TRIM_PATTERN))
					.executes(c -> record(c.getSource(), ResourceArgument.getResource(c, "pattern", Registries.TRIM_PATTERN)))))
				.then(Commands.literal("reset")
					.executes(c -> reset(c.getSource(), c.getSource().getPlayerOrException()))
					.then(Commands.argument("player", EntityArgument.player())
						.executes(c -> reset(c.getSource(), EntityArgument.getPlayer(c, "player")))))));
	}

	private static int get(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		int level = Knowledge.level(player);
		source.sendSuccess(() -> Component.literal("Knowledge " + level + ": " + Knowledge.data(player).patterns()), false);
		return level;
	}

	/** Knowledge n = the first n patterns by id (works for datapack patterns too); capped at what exists. */
	private static int set(CommandSourceStack source, int n) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		int level = Knowledge.setLevel(source.getPlayerOrException(), n);
		source.sendSuccess(() -> Component.literal("Knowledge set to " + level + (level < n ? " (all patterns)" : "")), false);
		return level;
	}

	private static int record(CommandSourceStack source, Holder.Reference<TrimPattern> pattern) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		boolean added = Knowledge.record(player, pattern.key().identifier());
		source.sendSuccess(() -> Component.literal(added ? "Recorded " + pattern.key().identifier() : "Already recorded"), false);
		return added ? 1 : 0;
	}

	private static int reset(CommandSourceStack source, ServerPlayer player) {
		Knowledge.set(player, KnowledgeData.EMPTY);
		source.sendSuccess(() -> Component.literal("Knowledge reset for " + player.getName().getString()), false);
		return 1;
	}
}
