package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.client.station.TrimmingStationScreen;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.station.TrimmingStationMenu;
import io.github.mackle449.trimsgalore.station.TrimmingStations;
import io.github.mackle449.trimsgalore.trim.PieceRegions;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Screenshots of the trimming station, for review by eye: the block in the world (close up and at an angle), then the
 * station screen opened by using the block, with a small sample design painted through the screen's real mouse
 * handlers (chest and helmet), the armor backdrop button (iron, copper, diamond) and advanced mode.
 * Assertions are light: the screen is a {@link TrimmingStationScreen} and the drawn net differs from an empty one.
 * Written to {@code build/run/clientGameTest/station-screenshots}. Local only (not part of {@code ./gradlew build}).
 */
public class StationClientGameTest implements FabricClientGameTest {
	private static final int WINDOW_W = 1920;
	private static final int WINDOW_H = 1080;
	private static final int GUI_SCALE = 4;

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			try {
				run(context, world);
			} finally {
				context.runOnClient(mc -> mc.options.guiScale().set(0));
			}
		}
		String report = String.join("; ", notes);
		System.out.println("[Station] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Station FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("station-screenshots");
		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("weather clear");
		world.getServer().runCommand("gamemode spectator @p");
		BlockPos pos = world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			BlockPos p = BlockPos.containing(Math.floor(player.getX()) + 0.5, Math.floor(player.getY()), Math.floor(player.getZ()) + 3.5);
			player.level().setBlock(p, TrimmingStations.BLOCK.get().defaultBlockState(), 3);
			return p;
		});
		context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});

		// The block in the world: straight on and close, then at an angle (top and side).
		Vec3 target = Vec3.atCenterOf(pos);
		look(world, target.x, pos.getY(), target.z - 1.6, target);
		settle(context, world);
		context.takeScreenshot(TestScreenshotOptions.of("block_world").disableCounterPrefix().withDestinationDir(dir));
		look(world, target.x - 1.5, pos.getY() + 0.4, target.z - 1.5, target);
		settle(context, world);
		context.takeScreenshot(TestScreenshotOptions.of("block_world_angle").disableCounterPrefix().withDestinationDir(dir));

		// Open the station the way gameplay does: use the block (survival), with a blank template in the input.
		world.getServer().runCommand("gamemode survival @p");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.teleportTo(player.level(), target.x, pos.getY(), target.z - 1.6, Set.of(), 0f, 30f, false);
			io.github.mackle449.trimsgalore.knowledge.Knowledge.setLevel(player, 100); // the station needs knowledge 9
			player.getInventory().add(new ItemStack(Items.IRON_CHESTPLATE));
			player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
		});
		context.waitTicks(5);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
			player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
		});
		context.waitForScreen(TrimmingStationScreen.class);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			if (player.containerMenu instanceof TrimmingStationMenu menu) {
				menu.getSlot(TrimmingStationMenu.INPUT_SLOT).set(new ItemStack(TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get()));
			}
		});
		context.getInput().resizeWindow(WINDOW_W, WINDOW_H);
		context.runOnClient(mc -> mc.options.guiScale().set(GUI_SCALE));
		context.waitTicks(10);
		context.runOnClient(mc -> mc.resizeGui());
		context.waitTicks(5);
		boolean isStation = context.computeOnClient(mc -> mc.gui.screen() instanceof TrimmingStationScreen);
		if (!isStation) {
			failures.add("the opened screen is not a TrimmingStationScreen");
			return;
		}

		// Empty chest net, then the sample design on chest and helmet.
		press(context, "Chest");
		PixelImage emptyChest = screen(context, dir, "station_net_chest_empty");
		draw(context, EquipmentSlot.CHEST);
		PixelImage chest = screen(context, dir, "station_net_chest");
		press(context, "Helmet");
		draw(context, EquipmentSlot.HEAD);
		screen(context, dir, "station_net_head");

		int[] rect = context.computeOnClient(mc -> ((TrimmingStationScreen) mc.gui.screen()).netRect());
		double scale = (double) chest.width() / context.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
		int rx = (int) (rect[0] * scale);
		int ry = (int) (rect[1] * scale);
		int rw = (int) (rect[2] * scale);
		int rh = (int) (rect[3] * scale);
		long differing = PixelImage.compareRegion(emptyChest, rx, ry, chest, rx, ry, rw, rh).mismatches();
		notes.add("chest net: " + differing + " px differ from the empty net (region " + rw + "x" + rh + " px)");
		if (differing <= 0) {
			failures.add("the drawn chest net must differ from the empty one");
		}

		// Armor backdrop (chest tab): iron (default), then copper and diamond, picked through the 3D panel's armor
		// corner button (picker entries: iron 0, chainmail 1, copper 2, gold 3, diamond 4); then advanced mode.
		press(context, "Chest");
		press(context, "3D: Off");
		screen(context, dir, "station_armor_iron");
		pickArmor(context, 2);
		screen(context, dir, "station_armor_copper");
		pickArmor(context, 4);
		screen(context, dir, "station_armor_diamond");
		press(context, "3D: On");
		press(context, "Pins: Off");
		screen(context, dir, "station_advanced");
		notes.add("screenshots in " + dir);
	}

	/** Paints the sample on the current piece through the screen's mouse handlers: thick area, thin line, pinned shades. */
	private void draw(ClientGameTestContext context, EquipmentSlot slot) {
		PieceRegions.Region r = PieceRegions.regions(slot).get(3);
		int layer = r.layer();
		context.runOnClient(mc -> {
			TrimmingStationScreen s = (TrimmingStationScreen) mc.gui.screen();
			for (int i = 0; i < 4; i++) {
				stroke(s, InputConstants.MOUSE_BUTTON_LEFT, s.netCellCenter(layer, r.x() + 1, r.y() + 1 + i), s.netCellCenter(layer, r.x() + 4, r.y() + 1 + i));
			}
			stroke(s, InputConstants.MOUSE_BUTTON_LEFT, s.netCellCenter(layer, r.x(), r.y() + r.h() - 2), s.netCellCenter(layer, r.x() + r.w() - 1, r.y() + r.h() - 2));
			// Advanced: pin two shades in two columns (clicking a swatch turns advanced on).
			click(s, InputConstants.MOUSE_BUTTON_LEFT, s.swatchCenter(6));
			stroke(s, InputConstants.MOUSE_BUTTON_LEFT, s.netCellCenter(layer, r.x() + 6, r.y() + 1), s.netCellCenter(layer, r.x() + 6, r.y() + 4));
			click(s, InputConstants.MOUSE_BUTTON_LEFT, s.swatchCenter(1));
			stroke(s, InputConstants.MOUSE_BUTTON_LEFT, s.netCellCenter(layer, r.x() + 7, r.y() + 1), s.netCellCenter(layer, r.x() + 7, r.y() + 4));
		});
		context.waitTicks(3); // a frame must render so the button's label shows the new state
		press(context, "Pins: On"); // back to off, so the net shows the generated shading
	}

	/** Opens the armor picker with its corner button and clicks entry {@code index}, through the screen's mouse handler. */
	private static void pickArmor(ClientGameTestContext context, int index) {
		context.runOnClient(mc -> {
			TrimmingStationScreen s = (TrimmingStationScreen) mc.gui.screen();
			click(s, InputConstants.MOUSE_BUTTON_LEFT, s.armorButtonCenter());
		});
		context.waitTicks(3);
		context.runOnClient(mc -> {
			TrimmingStationScreen s = (TrimmingStationScreen) mc.gui.screen();
			click(s, InputConstants.MOUSE_BUTTON_LEFT, s.pickerCellCenter(index));
		});
		context.waitTicks(3);
	}

	/** Clicks a screen button by its label, then lets a frame render so labels reflect the new state. */
	private static void press(ClientGameTestContext context, String label) {
		context.clickScreenButton(label);
		context.waitTicks(3);
	}

	private static MouseButtonEvent event(int button, double[] at) {
		return new MouseButtonEvent(at[0], at[1], new MouseButtonInfo(button, 0));
	}

	private static void click(TrimmingStationScreen s, int button, double[] at) {
		s.mouseClicked(event(button, at), false);
		s.mouseReleased(event(button, at));
	}

	private static void stroke(TrimmingStationScreen s, int button, double[] from, double[] to) {
		s.mouseClicked(event(button, from), false);
		s.mouseDragged(event(button, to), to[0] - from[0], to[1] - from[1]);
		s.mouseReleased(event(button, to));
	}

	/** A screenshot of the open screen, read back as pixels. */
	private PixelImage screen(ClientGameTestContext context, Path dir, String name) {
		context.waitTicks(5);
		Path file = context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(dir));
		try (InputStream in = Files.newInputStream(file); NativeImage image = NativeImage.read(in)) {
			int[] argb = new int[image.getWidth() * image.getHeight()];
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					argb[y * image.getWidth() + x] = image.getPixel(x, y);
				}
			}
			return new PixelImage(image.getWidth(), image.getHeight(), argb);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read screenshot " + file, e);
		}
	}

	private void look(TestSingleplayerContext world, double x, double y, double z, Vec3 target) {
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

	private void settle(ClientGameTestContext context, TestSingleplayerContext world) {
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
	}
}
