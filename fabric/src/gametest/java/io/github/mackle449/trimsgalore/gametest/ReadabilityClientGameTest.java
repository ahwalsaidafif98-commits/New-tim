package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.client.grindstone.GrindstoneHint;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.nio.file.Path;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * Readability fixes: the grindstone warning for a designed, enchanted piece, and the swatch + hex tooltip of a
 * tuned palette (advanced tooltips on). Screenshots in {@code <game dir>/readability-screenshots}. Local only.
 */
public class ReadabilityClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("readability-screenshots");
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runCommand("gamemode survival @p");
			context.runOnClient(mc -> {
				mc.options.advancedItemTooltips = true;
				mc.options.guiScale().set(3);
			});
			world.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().get(0);
				ItemStack piece = new ItemStack(Items.IRON_CHESTPLATE);
				piece.enchant(server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION), 3);
				TrimPalette palette = TrimPalette.of(0xFFE8F0FF, 0xFFB5C8F5, 0xFF8AA6EA, 0xFF5E80D6, 0xFF3F5FBA, 0xFF2B4596, 0xFF1D3073, 0xFF121E4D);
				piece.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(
					new PatternSource.Design(TrimDesign.of(Cells.empty().with(22, 24, Cells.DRAWN), Cells.empty())),
					new PaletteSource.Colors(palette), Optional.empty(), false));
				player.openMenu(new SimpleMenuProvider((id, inv, p) -> new GrindstoneMenu(id, inv, ContainerLevelAccess.NULL),
					Component.translatable("container.grindstone_title")));
				player.containerMenu.getSlot(0).set(piece);
			});
			context.waitForScreen(GrindstoneScreen.class);
			context.waitTicks(10);
			context.getInput().setCursorPos(5, 5);
			context.waitTicks(2);
			context.takeScreenshot(TestScreenshotOptions.of("grindstone_warning").disableCounterPrefix().withDestinationDir(dir));
			int[] slot = context.computeOnClient(mc -> {
				double scale = mc.getWindow().getGuiScale();
				int left = (mc.gui.screen().width - 176) / 2;
				int top = (mc.gui.screen().height - 166) / 2;
				return new int[] {(int) ((left + 49 + 8) * scale), (int) ((top + 19 + 8) * scale)};
			});
			context.getInput().setCursorPos(slot[0], slot[1]);
			context.waitTicks(5);
			context.takeScreenshot(TestScreenshotOptions.of("tuned_trim_tooltip").disableCounterPrefix().withDestinationDir(dir));
			// The hint's lines are the same ones drawn: enchanted = only that; unenchanted = shards and the lost design.
			var lines = context.computeOnClient(mc -> {
				var menu = ((GrindstoneScreen) mc.gui.screen()).getMenu();
				return GrindstoneHint.lines(menu.getSlot(0).getItem(), menu.getSlot(1).getItem());
			});
			var unenchanted = context.computeOnClient(mc -> {
				ItemStack piece = ((GrindstoneScreen) mc.gui.screen()).getMenu().getSlot(0).getItem().copy();
				piece.remove(DataComponents.ENCHANTMENTS);
				return GrindstoneHint.lines(piece, ItemStack.EMPTY);
			});
			if (lines.size() != 1 || unenchanted.size() != 2) {
				throw new AssertionError("grindstone hint lines: " + lines + " / unenchanted " + unenchanted);
			}
			System.out.println("[Readability] hint lines " + lines + " / " + unenchanted + "; screenshots in " + dir);
		}
	}
}
