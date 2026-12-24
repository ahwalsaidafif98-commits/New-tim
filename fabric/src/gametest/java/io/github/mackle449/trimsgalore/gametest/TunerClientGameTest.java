package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.tuner.DustTunerScreen;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.pricing.Pigment;
import io.github.mackle449.trimsgalore.pricing.PigmentTable;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.Oklab;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleParams.Value;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import io.github.mackle449.trimsgalore.tuner.DustTunerMenu;
import io.github.mackle449.trimsgalore.tuner.DustTuners;
import io.github.mackle449.trimsgalore.tuner.TunerBill;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The Dust Tuner screen (step 3), for review against the workbench mock (v189; bill slots v221, Load popup v220): the
 * main page with bill slots empty (ghost), short (red), full and a leftover after the rows, a material row hovered (its
 * shades marked); the Load popup; a shade hovered ("60% Gold Ingot, ..."); the Advanced page with the Pulsing
 * color-stop timeline. Light assertions: the screen opens from the block on None, the slot layout reaches the server,
 * Craft is off while short and on with the bill in the slots, and pressing it fills the output and keeps the extras.
 * Screenshots in {@code build/run/clientGameTest/tuner-screenshots}. Local only.
 */
public class TunerClientGameTest implements FabricClientGameTest {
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
		System.out.println("[Tuner] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Tuner FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	/** Gold's own shades with shade 0 a far blue: the price needs a second material. */
	private static List<Integer> design() {
		Pigment p = PigmentTable.current().pigments().get(Identifier.withDefaultNamespace("gold"));
		List<Integer> out = new ArrayList<>(p.shades().stream().map(l -> Oklab.toArgb(l.l(), l.a(), l.b())).toList());
		out.set(0, 0xFF2040D0);
		return out;
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("tuner-screenshots");
		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("weather clear");
		List<Integer> shades = world.getServer().computeOnServer(server -> design());
		BlockPos pos = world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			BlockPos p = BlockPos.containing(Math.floor(player.getX()) + 0.5, Math.floor(player.getY()), Math.floor(player.getZ()) + 2.5);
			player.level().setBlock(p, DustTuners.BLOCK.get().defaultBlockState(), 3);
			player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); // creative would make the tuner free
			Knowledge.setLevel(player, 100);
			return p;
		});
		Vec3 target = Vec3.atCenterOf(pos);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.teleportTo(player.level(), target.x, pos.getY(), target.z - 1.6, Set.of(), 0f, 30f, false);
		});
		context.waitTicks(5);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
			player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
		});
		context.waitForScreen(DustTunerScreen.class);
		context.getInput().resizeWindow(WINDOW_W, WINDOW_H);
		context.runOnClient(mc -> mc.options.guiScale().set(GUI_SCALE));
		context.waitTicks(10);
		context.runOnClient(mc -> mc.resizeGui());
		context.waitTicks(5);
		String fresh = context.computeOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testStyleId().map(Object::toString).orElse("none"));
		notes.add("fresh style " + fresh);
		if (!"none".equals(fresh)) {
			failures.add("a fresh tuner should start on None, got " + fresh);
		}

		// Main page: Pulsing + glow, the two-material design (count 2); wait for the layout packet.
		context.runOnClient(mc -> {
			DustTunerScreen s = (DustTunerScreen) mc.gui.screen();
			s.testSelectStyle("pulsing");
			s.tunerPalette().load(shades.stream().mapToInt(Integer::intValue).toArray());
			s.tunerPalette().togglePin(0);
			s.tunerPalette().togglePin(7);
		});
		context.runOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testSetGlow(true));
		context.runOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testSetCount(2)); // materials need 2 each
		context.waitTicks(20);
		List<TunerBill.Row> billRows = context.computeOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testBillRows());
		int rows = billRows.size();
		notes.add("bill rows " + rows);
		if (rows < 4) {
			failures.add("the bill should list gem, two materials and the additive (and glow ink), got " + rows);
		}
		int serverLayout = world.getServer().computeOnServer(server ->
			server.getPlayerList().getPlayers().get(0).containerMenu instanceof DustTunerMenu m ? m.layoutItems().size() : -1);
		notes.add("server layout " + serverLayout);
		if (serverLayout != rows) {
			failures.add("the server's slot layout (" + serverLayout + ") should match the bill (" + rows + ")");
		}
		// Gem full, first material short by one, the rest empty (ghosts), and a leftover after the rows.
		List<ItemStack> partial = new ArrayList<>();
		for (int r = 0; r < rows; r++) {
			TunerBill.Row row = billRows.get(r);
			partial.add(r == 0 ? row.icon().copyWithCount(row.count()) : r == 1 ? row.icon().copyWithCount(row.count() - 1) : ItemStack.EMPTY);
		}
		fill(world, partial, new ItemStack(net.minecraft.world.item.Items.DIRT, 3));
		context.waitTicks(5);
		boolean shortActive = context.computeOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testCraftActive());
		if (shortActive) {
			failures.add("Craft should be off while the bill slots are short");
		}
		int materialRow = context.computeOnClient(mc -> {
			List<TunerBill.Row> r = ((DustTunerScreen) mc.gui.screen()).testBillRows();
			for (int i = 0; i < r.size(); i++) {
				if (r.get(i).kind() == TunerBill.Kind.MATERIAL) {
					return i;
				}
			}
			return 0;
		});
		hover(context, mc -> ((DustTunerScreen) mc.gui.screen()).billRowCenter(Math.min(materialRow + 1, rows - 1)));
		shot(context, dir, "tuner_main_bill_slots");
		context.runOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testSetLoadOpen(true));
		hover(context, mc -> ((DustTunerScreen) mc.gui.screen()).loadCellCenter(1)); // iron: its name as tooltip
		shot(context, dir, "tuner_load_popup");
		context.runOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testSetLoadOpen(false));
		hover(context, mc -> ((DustTunerScreen) mc.gui.screen()).swatchCenter(3));
		shot(context, dir, "tuner_main_shade_hover");
		// The whole bill, with two extra of the first material.
		List<ItemStack> full = new ArrayList<>();
		for (int r = 0; r < rows; r++) {
			TunerBill.Row row = billRows.get(r);
			full.add(row.icon().copyWithCount(row.count() + (r == 1 ? 2 : 0)));
		}
		fill(world, full, ItemStack.EMPTY);
		context.waitTicks(5);
		boolean craftActive = context.computeOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testCraftActive());
		notes.add("craft active " + craftActive);
		if (!craftActive) {
			failures.add("Craft should be enabled with the whole bill in the chest");
		} else {
			context.clickScreenButton("Craft");
			context.waitTicks(10);
			boolean crafted = world.getServer().computeOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().get(0);
				return player.containerMenu instanceof DustTunerMenu menu
					&& menu.getSlotItem(DustTunerMenu.OUTPUT_SLOT).has(TrimsGaloreComponents.TUNED.get());
			});
			int extras = world.getServer().computeOnServer(server ->
				server.getPlayerList().getPlayers().get(0).containerMenu instanceof DustTunerMenu m
					? m.ingredients().countItem(billRows.get(1).icon().getItem()) : -1);
			notes.add("crafted " + crafted + ", extras left " + extras);
			if (!crafted) {
				failures.add("pressing Craft did not put tuned dust in the output");
			}
			if (extras != 2) {
				failures.add("Craft should leave the 2 extra items in the slots, left " + extras);
			}
			shot(context, dir, "tuner_main_crafted");
		}

		// Main page with Voided: the enlarged chestplate (x4) and dust (x2) icons next to normal-size Voided slot icons
		// (review: same star grain, no blown-up star texels), then back to Pulsing.
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			Holder<TrimStyle> voided = player.level().registryAccess().lookupOrThrow(TrimStyle.KEY)
				.getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id("voided")));
			Holder<TrimPattern> sentry = player.level().registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY);
			ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
			chest.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(sentry, new PaletteSource.Colors(TrimPalette.of(
				0xFFFFA0A0, 0xFFFF7070, 0xFFF04848, 0xFFD83030, 0xFFC02020, 0xFFA01414, 0xFF800C0C, 0xFF600808)), Optional.of(voided)));
			ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
			dust.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(TrimMaterials.GOLD));
			dust.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(voided));
			player.getInventory().setItem(9, chest);
			player.getInventory().setItem(10, dust);
		});
		context.runOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testSelectStyle("voided"));
		context.getInput().setCursorPos(2, 2);
		shot(context, dir, "tuner_main_voided_icons");
		context.runOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testSelectStyle("pulsing"));

		// Tooltips and locked styles (knowledge 10 opens the tuner; Echoing needs 11).
		hover(context, mc -> ((DustTunerScreen) mc.gui.screen()).blendButtonCenter());
		shot(context, dir, "tuner_tooltip_blend");
		world.getServer().runOnServer(server -> Knowledge.setLevel(server.getPlayerList().getPlayers().get(0), 10));
		context.runOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testSelectStyle("echoing"));
		context.waitTicks(10);
		hover(context, mc -> ((DustTunerScreen) mc.gui.screen()).styleButtonCenter());
		shot(context, dir, "tuner_locked_style");
		world.getServer().runOnServer(server -> Knowledge.setLevel(server.getPlayerList().getPlayers().get(0), 100));
		context.runOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).testSelectStyle("pulsing"));
		context.waitTicks(10);
		context.getInput().setCursorPos(2, 2);

		// Advanced page: Pulsing, fading between three stops with an own curve.
		context.runOnClient(mc -> {
			DustTunerScreen s = (DustTunerScreen) mc.gui.screen();
			s.testOpenAdvanced();
			s.testSetValue("mode", new Value.Text("fade"));
			s.testSetValue("color_fade", new Value.Text("smooth"));
			s.testSetValue("stops", new Value.Pairs(List.of(new Value.Pair(0.1, 0), new Value.Pair(0.45, 3), new Value.Pair(0.8, 6))));
			s.testSetValue("curve", new Value.Pairs(List.of(new Value.Pair(0, 0), new Value.Pair(0.3, -0.8), new Value.Pair(0.6, -0.2))));
			s.testSetValue("period_ticks", new Value.Num(120));
		});
		context.getInput().setCursorPos(2, 2);
		shot(context, dir, "tuner_advanced_pulsing");

		// Voided on the Advanced page's 3D stand (review against worn Voided: star size and drift, no z-fighting).
		context.runOnClient(mc -> {
			DustTunerScreen s = (DustTunerScreen) mc.gui.screen();
			s.testSelectStyle("voided");
			s.testOpenAdvanced();
		});
		context.getInput().setCursorPos(WINDOW_W / 2.0, WINDOW_H / 2.0);
		shot(context, dir, "tuner_preview_voided_t0");
		context.waitTicks(40);
		shot(context, dir, "tuner_preview_voided_t1");

		notes.add("screenshots in " + dir);
	}

	/** Server: puts {@code rows.get(i)} in ingredient slot i (directly) and {@code leftover} after the rows. */
	private static void fill(TestSingleplayerContext world, List<ItemStack> rows, ItemStack leftover) {
		world.getServer().runOnServer(server -> {
			if (server.getPlayerList().getPlayers().get(0).containerMenu instanceof DustTunerMenu m) {
				m.ingredients().clearContent();
				for (int i = 0; i < rows.size(); i++) {
					m.ingredients().setItem(i, rows.get(i).copy());
				}
				m.ingredients().setItem(rows.size(), leftover.copy());
				m.broadcastChanges();
			}
		});
	}

	private static void hover(ClientGameTestContext context, java.util.function.Function<net.minecraft.client.Minecraft, double[]> at) {
		double[] p = context.computeOnClient(at::apply);
		double scale = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
		context.getInput().setCursorPos(p[0] * scale, p[1] * scale);
		context.waitTicks(3);
	}

	private static void shot(ClientGameTestContext context, Path dir, String name) {
		context.waitTicks(5);
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(dir));
	}
}
