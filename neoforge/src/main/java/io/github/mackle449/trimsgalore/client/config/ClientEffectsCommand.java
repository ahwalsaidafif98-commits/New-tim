package io.github.mackle449.trimsgalore.client.config;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * {@code /trimsgalore_client effects [on|off]}: client-side only (NeoForge client commands, works on any server); the
 * twin of Fabric's. {@code off} reduces trim effects ({@link TrimsGaloreClientConfig#reduceEffects}), {@code on}
 * restores them; no argument reports the current state. Applies at once and saves {@code config/trimsgalore-client.json}.
 */
public final class ClientEffectsCommand {
	private ClientEffectsCommand() {
	}

	public static void register() {
		NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) -> event.getDispatcher().register(
			Commands.literal("trimsgalore_client").then(Commands.literal("effects")
				.executes(ClientEffectsCommand::report)
				.then(Commands.literal("on").executes(c -> set(c, false)))
				.then(Commands.literal("off").executes(c -> set(c, true))))));
	}

	private static int report(CommandContext<CommandSourceStack> context) {
		context.getSource().sendSuccess(ClientEffectsCommand::state, false);
		return 1;
	}

	private static int set(CommandContext<CommandSourceStack> context, boolean reduce) {
		boolean saved = TrimsGaloreClientConfig.setAndSave(reduce);
		context.getSource().sendSuccess(ClientEffectsCommand::state, false);
		if (!saved) {
			context.getSource().sendFailure(Component.translatable("message.trimsgalore.client.effects.not_saved"));
		}
		return 1;
	}

	private static Component state() {
		return Component.translatable(TrimsGaloreClientConfig.reduceEffects()
			? "message.trimsgalore.client.effects.reduced" : "message.trimsgalore.client.effects.full");
	}
}
