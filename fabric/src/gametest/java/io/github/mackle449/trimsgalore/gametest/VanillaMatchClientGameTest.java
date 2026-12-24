package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.client.station.VanillaDesigns;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/**
 * A station design loaded from a vanilla pattern ({@link VanillaDesigns}) against that pattern, on chainmail (holes the
 * design must draw over) and on iron armor with the iron material (the darker palette): the same armor stand wears one,
 * then the other, and the screenshots must be pixel-identical around the stand; for iron the inventory icons too.
 * A side-by-side shot per armor (vanilla on the left of the picture, design on the right) is kept for review.
 * Local only (needs a real client; not part of {@code ./gradlew build}).
 */
public class VanillaMatchClientGameTest implements FabricClientGameTest {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final Map<EquipmentSlot, Item> CHAINMAIL = Map.of(
		EquipmentSlot.HEAD, Items.CHAINMAIL_HELMET, EquipmentSlot.CHEST, Items.CHAINMAIL_CHESTPLATE,
		EquipmentSlot.LEGS, Items.CHAINMAIL_LEGGINGS, EquipmentSlot.FEET, Items.CHAINMAIL_BOOTS);
	private static final Map<EquipmentSlot, Item> IRON = Map.of(
		EquipmentSlot.HEAD, Items.IRON_HELMET, EquipmentSlot.CHEST, Items.IRON_CHESTPLATE,
		EquipmentSlot.LEGS, Items.IRON_LEGGINGS, EquipmentSlot.FEET, Items.IRON_BOOTS);
	/** A trim must change at least this many pixels vs the untrimmed stand, so identity is not trivially true. */
	private static final long MIN_TRIM_PIXELS = 300;

	private enum Wear {
		UNTRIMMED, VANILLA, DESIGN
	}

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(context, world);
		}
		String report = String.join("; ", notes);
		System.out.println("[VanillaMatch] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Design vs vanilla pattern FAILED: " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("vanilla-match-screenshots");
		// Silence: the pattern with the most pixels over chainmail's holes.
		Holder<TrimPattern> pattern = world.getServer().computeOnServer(
			s -> s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SILENCE));
		Holder<TrimMaterial> iron = world.getServer().computeOnServer(
			s -> s.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.IRON));
		TrimDesign design = context.computeOnClient(mc -> VanillaDesigns.load(mc.getResourceManager(), pattern.value()).orElseThrow());

		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("weather clear");
		world.getServer().runCommand("gamemode spectator @p");
		double[] origin = world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			double x = Math.floor(player.getX()) + 0.5;
			double y = Math.floor(player.getY());
			double z = Math.floor(player.getZ()) + 0.5;
			// 8.5 deg, not 8: at 8 one iron edge pixel fell on a texel corner, where vanilla (512px atlas slot) and a
			// design (own 64px texture) round the UV to neighbouring texels; that is GPU rounding, not a design difference.
			player.teleportTo(player.level(), x, y, z, Set.of(), 0f, 8.5f, false);
			return new double[] {x, y, z};
		});
		context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});

		for (Map.Entry<String, Map<EquipmentSlot, Item>> armor : List.of(Map.entry("chainmail", CHAINMAIL), Map.entry("iron", IRON))) {
			String name = armor.getKey();
			// One stand, same place: identity.
			spawnStands(world, origin, 0.0);
			PixelImage bare = wornShot(context, world, dir, name + "_untrimmed", armor.getValue(), pattern, iron, design, Wear.UNTRIMMED);
			PixelImage vanilla = wornShot(context, world, dir, name + "_vanilla", armor.getValue(), pattern, iron, design, Wear.VANILLA);
			PixelImage ours = wornShot(context, world, dir, name + "_design", armor.getValue(), pattern, iron, design, Wear.DESIGN);
			int[] r = {bare.width() * 38 / 100, bare.height() * 8 / 100, bare.width() * 24 / 100, bare.height() * 80 / 100};
			checkPair(name + " worn", r, bare, vanilla, ours);
			// Two stands side by side, for the eye. Facing +z, +x is the left of the picture.
			spawnStands(world, origin, 0.7, -0.7);
			wornShot(context, world, dir, name + "_side_by_side", armor.getValue(), pattern, iron, design, Wear.VANILLA, Wear.DESIGN);
		}

		// Inventory icons, iron on iron: vanilla's item model picks the darker palette; the design's icon must match.
		world.getServer().runCommand("gamemode survival @p");
		context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		context.getInput().setCursorPos(2, 2);
		PixelImage bare = iconShot(context, world, dir, "icons_untrimmed", pattern, iron, design, Wear.UNTRIMMED);
		PixelImage vanilla = iconShot(context, world, dir, "icons_vanilla", pattern, iron, design, Wear.VANILLA);
		PixelImage ours = iconShot(context, world, dir, "icons_design", pattern, iron, design, Wear.DESIGN);
		int[] slots = context.computeOnClient(mc -> {
			int scale = (int) mc.getWindow().getGuiScale();
			int left = (mc.getWindow().getGuiScaledWidth() - 176) / 2;
			int top = (mc.getWindow().getGuiScaledHeight() - 166) / 2;
			return new int[] {(left + 7) * scale, (top + 83) * scale, 74 * scale, 18 * scale}; // inventory slots 9..12
		});
		checkPair("iron icons", slots, bare, vanilla, ours);
		context.setScreen(() -> null);
		notes.add("screenshots in " + dir);
	}

	private void checkPair(String label, int[] r, PixelImage bare, PixelImage vanilla, PixelImage ours) {
		long trim = PixelImage.compareRegion(bare, r[0], r[1], vanilla, r[0], r[1], r[2], r[3]).mismatches();
		PixelImage.Diff diff = PixelImage.compareRegion(vanilla, r[0], r[1], ours, r[0], r[1], r[2], r[3]);
		notes.add(label + ": vanilla trim changes " + trim + " px, design differs from vanilla at " + diff.mismatches() + " px");
		long minimum = label.endsWith("icons") ? 20 : MIN_TRIM_PIXELS;
		if (trim < minimum) {
			failures.add(label + ": the vanilla trim must change >= " + minimum + " px, got " + trim);
		}
		if (!diff.identical()) {
			failures.add(label + ": " + diff.describe());
		}
	}

	/** Replaces every stand with one per x offset, 3 blocks ahead (far enough apart to be told apart by x). */
	private static void spawnStands(TestSingleplayerContext world, double[] origin, double... offsets) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			for (ArmorStand old : player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8))) {
				old.discard();
			}
			for (double offset : offsets) {
				ArmorStand stand = new ArmorStand(player.level(), origin[0] + offset, origin[1], origin[2] + 3.0);
				stand.setNoGravity(true);
				stand.setYRot(180f);
				player.level().addFreshEntity(stand);
			}
		});
	}

	/** Dresses the stands (ordered by descending x: left to right in the picture) in {@code wears} and takes a shot. */
	private PixelImage wornShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, String name,
		Map<EquipmentSlot, Item> armor, Holder<TrimPattern> pattern, Holder<TrimMaterial> material, TrimDesign design, Wear... wears) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			List<ArmorStand> stands = new ArrayList<>(player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)));
			stands.sort((a, b) -> Double.compare(b.getX(), a.getX()));
			if (stands.size() != wears.length) {
				throw new IllegalStateException("expected " + wears.length + " stands, found " + stands.size());
			}
			for (int i = 0; i < wears.length; i++) {
				for (EquipmentSlot slot : SLOTS) {
					stands.get(i).setItemSlot(slot, stack(armor.get(slot), slot, pattern, material, design, wears[i]));
				}
			}
		});
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
		return shot(context, dir, name);
	}

	private PixelImage iconShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, String name,
		Holder<TrimPattern> pattern, Holder<TrimMaterial> material, TrimDesign design, Wear wear) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			for (int i = 0; i < SLOTS.length; i++) {
				player.getInventory().setItem(9 + i, stack(IRON.get(SLOTS[i]), SLOTS[i], pattern, material, design, wear));
			}
		});
		context.waitTicks(10);
		return shot(context, dir, name);
	}

	/** The armor piece with the vanilla trim, or with the design's part as the smithing table would write it. */
	private static ItemStack stack(Item item, EquipmentSlot slot, Holder<TrimPattern> pattern, Holder<TrimMaterial> material,
		TrimDesign design, Wear wear) {
		ItemStack stack = new ItemStack(item);
		if (wear == Wear.VANILLA) {
			stack.set(DataComponents.TRIM, new ArmorTrim(material, pattern));
		} else if (wear == Wear.DESIGN) {
			stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(new PatternSource.Design(design.partFor(slot).orElseThrow()),
				new PaletteSource.Ref(material.value().paletteId()), Optional.empty()));
		}
		return stack;
	}

	private static PixelImage shot(ClientGameTestContext context, Path dir, String name) {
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
}
