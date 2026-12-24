package io.github.mackle449.trimsgalore.client.config;

import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/**
 * {@code /trimsgalore_client effects [on|off]}: client-side only (Fabric client commands, works on any server). {@code off}
 * reduces trim effects ({@link TrimsGaloreClientConfig#reduceEffects}), {@code on} restores them; no argument reports the
 * current state. Applies at once and saves {@code config/trimsgalore-client.json}.
 */
public final class ClientEffectsCommand {
	private ClientEffectsCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
			ClientCommands.literal("trimsgalore_client").then(ClientCommands.literal("effects")
				.executes(ClientEffectsCommand::report)
				.then(ClientCommands.literal("on").executes(c -> set(c, false)))
				.then(ClientCommands.literal("off").executes(c -> set(c, true))))));
	}

	private static int report(CommandContext<FabricClientCommandSource> context) {
		context.getSource().sendFeedback(state());
		return 1;
	}

	private static int set(CommandContext<FabricClientCommandSource> context, boolean reduce) {
		boolean saved = TrimsGaloreClientConfig.setAndSave(reduce);
		context.getSource().sendFeedback(state());
		if (!saved) {
			context.getSource().sendError(Component.translatable("message.trimsgalore.client.effects.not_saved"));
		}
		return 1;
	}

	private static Component state() {
		return Component.translatable(TrimsGaloreClientConfig.reduceEffects()
			? "message.trimsgalore.client.effects.reduced" : "message.trimsgalore.client.effects.full");
	}
}
