package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.mortar.MortarBlockEntity;
import io.github.mackle449.trimsgalore.mortar.Mortars;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * The mortar block in the world (placeholder look) holding items: a full bowl, then three items half ground (they
 * shrink). Asserts the client received the contents. Screenshots in {@code build/run/clientGameTest/mortar-screenshots}.
 */
public class MortarClientGameTest implements FabricClientGameTest {
	private static final Item[] FULL = {Items.GOLD_INGOT, Items.REDSTONE, Items.DIAMOND, Items.EMERALD,
		Items.LAPIS_LAZULI, Items.AMETHYST_SHARD, Items.COPPER_INGOT, Items.QUARTZ};

	private final List<String> failures = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(context, world);
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("Mortar FAILED: " + String.join("; ", failures));
		}
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("mortar-screenshots");
		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("weather clear");
		world.getServer().runCommand("gamemode spectator @p");
		BlockPos pos = world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			BlockPos p = BlockPos.containing(Math.floor(player.getX()) + 0.5, Math.floor(player.getY()), Math.floor(player.getZ()) + 2.5);
			player.level().setBlock(p, Mortars.BLOCK.get().defaultBlockState(), 3);
			MortarBlockEntity mortar = (MortarBlockEntity) player.level().getBlockEntity(p);
			for (Item item : FULL) {
				mortar.insert(new ItemStack(item), player);
			}
			return p;
		});
		context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});
		Vec3 target = Vec3.atCenterOf(pos).add(0, -0.3, 0);
		look(world, target.x - 0.9, pos.getY() - 0.4, target.z - 0.9, target);
		settle(context, world);
		int clientCount = context.computeOnClient(mc -> mc.level.getBlockEntity(pos) instanceof MortarBlockEntity m ? m.count() : -1);
		if (clientCount != FULL.length) {
			failures.add("client sees " + clientCount + " items, expected " + FULL.length);
		}
		context.takeScreenshot(TestScreenshotOptions.of("mortar_full").disableCounterPrefix().withDestinationDir(dir));

		// Three items, 4 of 6 grind steps done: the items have shrunk.
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			MortarBlockEntity mortar = (MortarBlockEntity) player.level().getBlockEntity(pos);
			while (mortar.count() > 3) {
				mortar.removeLast();
			}
			for (int i = 0; i < 4; i++) {
				mortar.grind(player.level(), player);
			}
		});
		settle(context, world);
		int progress = context.computeOnClient(mc -> mc.level.getBlockEntity(pos) instanceof MortarBlockEntity m ? m.progress() : -1);
		if (progress != 4) {
			failures.add("client progress " + progress + ", expected 4");
		}
		context.takeScreenshot(TestScreenshotOptions.of("mortar_grinding").disableCounterPrefix().withDestinationDir(dir));
	}

	private static void look(TestSingleplayerContext world, double x, double y, double z, Vec3 target) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			double dx = target.x - x;
			double dz = target.z - z;
			double dy = target.y - (y + 1.62);
			float yaw = (float) (-Math.atan2(dx, dz) * 180 / Math.PI);
			float pitch = (float) (-Math.atan2(dy, Math.hypot(dx, dz)) * 180 / Math.PI);
			player.teleportTo(player.level(), x, y, z, Set.of(), yaw, pitch, false);
		});
	}

	private static void settle(ClientGameTestContext context, TestSingleplayerContext world) {
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
	}
}
