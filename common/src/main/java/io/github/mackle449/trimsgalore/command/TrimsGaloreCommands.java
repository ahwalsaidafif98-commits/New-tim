package io.github.mackle449.trimsgalore.command;

import com.mojang.brigadier.CommandDispatcher;
import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTestPalettes;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.util.Optional;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.TrimPattern;

/**
 * {@code /trimsgalore knowledge get|set <n>|record <pattern>|reset [player]} (op level 2; for testing), and the dev-only
 * {@code /trimsgalore trim <pattern> <palette|test>} and {@code /trimsgalore dev_scene} ({@link DevSceneCommand}), registered only in a
 * development environment.
 */
public final class TrimsGaloreCommands {
	private TrimsGaloreCommands() {
	}

	public static void register() {
		Services.DATA.registerCommands((dispatcher, context) -> {
			KnowledgeCommand.register(dispatcher, context);
			if (Services.PLATFORM.isDevelopmentEnvironment()) {
				build(dispatcher, context);
			}
		});
	}

	private static void build(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
		dispatcher.register(Commands.literal("trimsgalore")
			.then(DevSceneCommand.node())
			.then(Commands.literal("trim")
				.then(Commands.argument("pattern", ResourceArgument.resource(context, Registries.TRIM_PATTERN))
					.then(Commands.literal("test").executes(c -> run(c.getSource(),
						ResourceArgument.getResource(c, "pattern", Registries.TRIM_PATTERN),
						new PaletteSource.Colors(TrimsGaloreTestPalettes.HOT_PINK))))
					.then(Commands.argument("palette", IdentifierArgument.id()).executes(c -> run(c.getSource(),
						ResourceArgument.getResource(c, "pattern", Registries.TRIM_PATTERN),
						new PaletteSource.Ref(IdentifierArgument.getId(c, "palette"))))))));
	}

	private static int run(CommandSourceStack source, Holder<TrimPattern> pattern, PaletteSource palette) {
		var player = source.getPlayer();
		if (player == null || !applyTrim(player.getMainHandItem(), pattern, palette)) {
			source.sendFailure(Component.literal("Hold an item in your main hand"));
			return 0;
		}
		source.sendSuccess(() -> Component.literal("Set trimsgalore:trim on held item"), false);
		return 1;
	}

	/** Underlying setter (also used by GameTests): false if the stack is empty. */
	public static boolean applyTrim(ItemStack stack, Holder<TrimPattern> pattern, PaletteSource palette) {
		if (stack.isEmpty()) {
			return false;
		}
		stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern, palette, Optional.empty()));
		return true;
	}
}
