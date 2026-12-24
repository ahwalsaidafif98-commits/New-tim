package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingTrims;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/**
 * Many animated trims at once on the live clock: an armor stand in a full set of every style (colored and special, plus
 * a pulsing drawn design) while the player wears, holds and swaps animated armor. Passes if nothing throws, frames
 * repaint and the steady stretches create no cache textures. Counts go to the log; screenshots to
 * {@code perf-screenshots/}. Local only, like the other client GameTests.
 */
public class PerfClientGameTest implements FabricClientGameTest {
	private static final TrimPalette RED = TrimPalette.of(
		0xFFFFA0A0, 0xFFFF7070, 0xFFF04848, 0xFFD83030, 0xFFC02020, 0xFFA01414, 0xFF800C0C, 0xFF600808);
	private static final String[] STYLES = {"pulsing", "magmatic", "gateway", "echoing", "slime", "twinkling", "voided"};
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			try {
				run(context, world);
			} finally {
				context.runOnClient(mc -> {
					mc.options.setCameraType(CameraType.FIRST_PERSON);
					EchoingTrims.reset(mc);
					CustomTrimTextures.cache().clear();
				});
			}
		}
		String report = String.join("; ", notes);
		System.out.println("[Perf] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Perf scene FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private static ItemStack trimmed(ItemStack stack, PatternSource pattern, PaletteSource palette, Holder<TrimStyle> style,
		boolean pulsingStops) {
		Optional<StyleParams> params = pulsingStops ? Optional.of(new StyleParams(Map.of(
			"mode", new StyleParams.Value.Text("fade"), "period_ticks", new StyleParams.Value.Num(120)))) : Optional.empty();
		stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern, palette, Optional.of(style), false, params));
		return stack;
	}

	private static ItemStack piece(EquipmentSlot slot) {
		return new ItemStack(switch (slot) {
			case HEAD -> Items.IRON_HELMET;
			case CHEST -> Items.IRON_CHESTPLATE;
			case LEGS -> Items.IRON_LEGGINGS;
			default -> Items.IRON_BOOTS;
		});
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("perf-screenshots");
		StyleRenderer.overrideClock(null);
		Holder<TrimPattern> sentry = world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY));
		List<Holder<TrimStyle>> styles = world.getServer().computeOnServer(s -> {
			List<Holder<TrimStyle>> out = new ArrayList<>();
			for (String name : STYLES) {
				out.add(s.registryAccess().lookupOrThrow(TrimStyle.KEY)
					.getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(name))));
			}
			return out;
		});
		Cells cells = Cells.empty();
		for (int x = 0; x < Cells.WIDTH; x++) {
			for (int y = 0; y < Cells.HEIGHT; y++) {
				if ((x + y) % 3 == 0) {
					cells = cells.with(x, y, Cells.DRAWN);
				}
			}
		}
		PatternSource vanilla = new PatternSource.Vanilla(sentry);
		PatternSource design = new PatternSource.Design(new TrimDesign(Optional.of("perf"), cells, cells));

		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("weather clear");
		world.getServer().runCommand("gamemode creative @p");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			double x = Math.floor(player.getX()) + 0.5;
			double y = Math.floor(player.getY());
			double z = Math.floor(player.getZ()) + 0.5;
			player.teleportTo(player.level(), x, y, z, Set.of(), 0f, 10f, false);
			// Front row: every style on a colored palette; back row: every style special; one pulsing design.
			for (int row = 0; row < 2; row++) {
				for (int i = 0; i < styles.size(); i++) {
					ArmorStand stand = new ArmorStand(player.level(), x + (i - 3) * 1.2, y, z + 4.5 + row * 2.0);
					stand.setNoGravity(true);
					stand.setYRot(180f);
					for (EquipmentSlot slot : SLOTS) {
						PaletteSource palette = row == 1 ? new PaletteSource.None()
							: slot == EquipmentSlot.FEET ? new PaletteSource.Blend(DustComposition.of(TrimMaterials.GOLD))
							: new PaletteSource.Colors(RED);
						stand.setItemSlot(slot, trimmed(piece(slot), vanilla, palette, styles.get(i), false));
					}
					player.level().addFreshEntity(stand);
				}
			}
			ArmorStand drawn = new ArmorStand(player.level(), x + 5.0, y, z + 4.5);
			drawn.setNoGravity(true);
			drawn.setYRot(180f);
			for (EquipmentSlot slot : SLOTS) {
				drawn.setItemSlot(slot, trimmed(piece(slot), design, new PaletteSource.Colors(RED), styles.get(slot.ordinal() % 2 == 0 ? 0 : 3),
					slot.ordinal() % 2 == 0));
			}
			player.level().addFreshEntity(drawn);
			// Hotbar and inventory: animated icons (armor and dust) of every style.
			player.getInventory().clearContent();
			player.getInventory().setSelectedSlot(0);
			for (int i = 0; i < styles.size(); i++) {
				player.getInventory().setItem(i, trimmed(piece(EquipmentSlot.HEAD), vanilla, new PaletteSource.Colors(RED), styles.get(i), false));
				ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
				dust.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(TrimMaterials.GOLD));
				dust.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(styles.get(i)));
				player.getInventory().setItem(9 + i, dust);
			}
			player.containerMenu.broadcastChanges();
		});
		context.waitTicks(40);
		world.getConnection().waitForChunksRender();
		shot(context, dir, "stands");

		context.waitTicks(200); // warm up: every stream is drawn at least once
		steady(context, "armor stands, first person", 300);
		shot(context, dir, "stands_later");

		// The player puts on armor with the use key (third person), then swaps helmets through every style.
		context.runOnClient(mc -> {
			mc.player.getInventory().setSelectedSlot(0);
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			mc.player.setXRot(-90f); // the center stand is in reach ahead: aimed at it, use would swap the helmet onto it
		});
		context.waitTicks(2); // the crosshair target is picked on the next tick
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(20);
		context.runOnClient(mc -> mc.player.setXRot(10f));
		if (!context.computeOnClient(mc -> mc.player.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET))) {
			failures.add("the use key did not equip the helmet");
		}
		shot(context, dir, "player_helmet_on");
		long[] swapStart = counts(context);
		for (int i = 0; i < styles.size() * 3; i++) {
			int index = i;
			world.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().get(0);
				for (EquipmentSlot slot : SLOTS) {
					player.setItemSlot(slot, trimmed(piece(slot), vanilla,
						index % 2 == 0 ? new PaletteSource.Colors(RED) : new PaletteSource.None(),
						styles.get((index + slot.ordinal()) % styles.size()), false));
				}
			});
			context.waitTicks(10);
			if (i == styles.size()) {
				context.runOnClient(mc -> CustomTrimTextures.cache().clear()); // a reload-style drop while everything draws
			}
		}
		long[] swapEnd = counts(context);
		notes.add("swapping the player's set " + styles.size() * 3 + " times: " + (swapEnd[0] - swapStart[0]) + " builds");
		// The swaps' equip sounds leave Echoing wearers blooming, and a blooming wearer draws no idle stream: wait the
		// blooms out, so the idle streams dropped above are back before counting.
		context.waitTicks(200);
		steady(context, "stands + player wearing, third person", 300);
		shot(context, dir, "player_set_on");

		context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		context.waitTicks(100);
		steady(context, "inventory open with animated icons", 200);
		shot(context, dir, "inventory");
		context.setScreen(() -> null);
		context.waitTicks(40);

		long[] end = counts(context);
		notes.add("end: " + end[2] + " cache textures, " + end[3] + " ids, " + end[4] + " bloom textures; screenshots in " + dir);
		if (end[2] != end[3]) {
			failures.add(end[3] + " texture ids live for " + end[2] + " textures");
		}
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(16)).forEach(ArmorStand::discard);
			player.getInventory().clearContent();
		});
	}

	private void steady(ClientGameTestContext context, String what, int ticks) {
		long[] start = counts(context);
		context.waitTicks(ticks);
		long[] end = counts(context);
		double seconds = ticks / 20.0;
		long builds = end[0] - start[0];
		long repaints = end[1] - start[1];
		String line = String.format("%s, %d ticks: %.2f texture creations/s, %.0f repaints/s, %d textures", what, ticks,
			builds / seconds, repaints / seconds, end[2]);
		notes.add(line);
		System.out.println("[Perf] " + line);
		if (builds != 0) {
			failures.add(what + ": steady animation created " + builds + " textures");
		}
		if (repaints == 0) {
			failures.add(what + ": nothing was repainted (no frames drawn?)");
		}
	}

	/** {builds, repaints, entries, live texture ids, per-wearer bloom textures}, read on the render thread. */
	private static long[] counts(ClientGameTestContext context) {
		return context.computeOnClient(mc -> {
			CustomTrimTextureCache cache = CustomTrimTextures.cache();
			return new long[] {cache.textureBuilds(), cache.textureRepaints(), cache.size(), cache.liveTextureIds(),
				EchoingTrims.bloomTextureCount()};
		});
	}

	private static void shot(ClientGameTestContext context, Path dir, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(dir));
	}
}
