package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedPipeline;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedRenderer;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntPredicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.level.block.Blocks;

/**
 * Voided (vanilla's end portal shader, patched at runtime, on a per-texel trim mesh): worn colored and special trims
 * change only trim pixels and animate (the shader's GameTime drift: two times differ), recolors carry no end portal
 * colors (a gray palette draws gray, a black one black), item frame and inventory icons show it and animate, and
 * held/dropped items are captured for review. Screenshots go to {@code voided-screenshots/}.
 * Local only, like the other client GameTests.
 */
public class VoidedClientGameTest implements FabricClientGameTest {
	private static final TrimPalette RED = TrimPalette.of(
		0xFFFFA0A0, 0xFFFF7070, 0xFFF04848, 0xFFD83030, 0xFFC02020, 0xFFA01414, 0xFF800C0C, 0xFF600808);
	private static final TrimPalette GRAY = TrimPalette.of(
		0xFFF0F0F0, 0xFFD8D8D8, 0xFFC0C0C0, 0xFFA8A8A8, 0xFF909090, 0xFF787878, 0xFF606060, 0xFF484848);
	private static final TrimPalette BLACK = TrimPalette.of(
		0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000);
	/** Red front layers over four black back shades: the sky and the far stars must be black. */
	private static final TrimPalette HALF_BLACK = TrimPalette.of(
		0xFFFFA0A0, 0xFFFF7070, 0xFFF04848, 0xFFD83030, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000);
	/** Trim pixels allowed to miss a recolor's color rule, as a fraction (edge pixels showing what is behind). */
	private static final double HUE_TOLERANCE = 0.02;
	/** Off-trim pixels allowed per shot, as a fraction of the trim's own pixels (pixel centers exactly on a texel edge). */
	private static final double OFF_TRIM_TOLERANCE = 0.01;

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(context, world);
		}
		String report = String.join("; ", notes);
		System.out.println("[Voided] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Voided rendering FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("voided-screenshots");
		Holder<TrimPattern> sentry = world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY));
		Holder<TrimStyle> voided = world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id("voided"))));
		if (!(voided.value().effect() instanceof StyleEffect.EndPortal) || !voided.value().special()) {
			failures.add("trimsgalore:voided is not a special end_portal style: " + voided.value());
		}
		Optional<Holder<TrimStyle>> none = Optional.empty();
		Optional<Holder<TrimStyle>> style = Optional.of(voided);
		Function<PaletteSource, Function<Optional<Holder<TrimStyle>>, Function<ItemStack, ItemStack>>> trim = palette -> st -> stack -> {
			stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(sentry, palette, st));
			return stack;
		};
		PaletteSource colored = new PaletteSource.Colors(RED);
		PaletteSource special = new PaletteSource.None();

		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("weather clear");
		world.getServer().runCommand("gamemode spectator @p");
		BlockPos origin = world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			double x = Math.floor(player.getX()) + 0.5;
			double y = Math.floor(player.getY());
			double z = Math.floor(player.getZ()) + 0.5;
			player.teleportTo(player.level(), x, y, z, Set.of(), 0f, 8f, false);
			ArmorStand stand = new ArmorStand(player.level(), x, y, z + 3.0);
			stand.setNoGravity(true);
			stand.setYRot(180f);
			player.level().addFreshEntity(stand);
			return BlockPos.containing(x, y, z);
		});
		hud(context, false);
		context.runOnClient(mc -> VoidedRenderer.recordQuadStats = true);

		// ---- worn: only trim pixels change; colored and special; two times differ ----
		PixelImage untrimmed = wornShot(context, world, dir, "worn_untrimmed", stack -> stack);
		PixelImage plain = wornShot(context, world, dir, "worn_red_unstyled", trim.apply(colored).apply(none));
		PixelImage redA = wornShot(context, world, dir, "worn_red_voided_t0", trim.apply(colored).apply(style));
		context.waitTicks(40);
		PixelImage redB = wornShot(context, world, dir, "worn_red_voided_t1", trim.apply(colored).apply(style));
		PixelImage rawA = wornShot(context, world, dir, "worn_special_voided_t0", trim.apply(special).apply(style));
		context.waitTicks(40);
		PixelImage rawB = wornShot(context, world, dir, "worn_special_voided_t1", trim.apply(special).apply(style));
		if (!context.computeOnClient(mc -> VoidedPipeline.ensureCompiled())) {
			failures.add("the Voided pipeline did not compile");
		}
		requireOnlyOnTrim("worn: red voided", untrimmed, plain, redA);
		requireOnlyOnTrim("worn: special voided", untrimmed, plain, rawA);
		requireDiffers("worn: red voided t0 vs t1", redA, redB);
		requireDiffers("worn: special voided t0 vs t1", rawA, rawB);
		requireDiffers("worn: red vs special voided", redA, rawA);
		// ---- recolors carry no end portal colors: gray draws gray (the purple sky is gray too), black draws black ----
		PaletteSource netherite = new PaletteSource.Blend(DustComposition.of(TrimMaterials.NETHERITE));
		PaletteSource halfBlack = new PaletteSource.Colors(HALF_BLACK);
		PixelImage gray = wornShot(context, world, dir, "worn_gray_voided", trim.apply(new PaletteSource.Colors(GRAY)).apply(style));
		PixelImage black = wornShot(context, world, dir, "worn_black_voided", trim.apply(new PaletteSource.Colors(BLACK)).apply(style));
		wornShot(context, world, dir, "worn_netherite_voided", trim.apply(netherite).apply(style));
		wornShot(context, world, dir, "worn_half_black_voided", trim.apply(halfBlack).apply(style));
		// Their mask is what Voided draws (plain vs the red Voided shot): the untrimmed shot, the first one taken, can
		// differ from later ones all over the frame.
		requireTrimPixels("worn: gray voided is neutral", plain, redA, gray, argb -> spread(argb) <= 3);
		requireTrimPixels("worn: black voided is black", plain, redA, black, argb -> brightest(argb) <= 8);
		long tinted = countTrimPixels(plain, redA, rawA, argb -> spread(argb) > 3);
		notes.add("worn: special voided has " + tinted + " tinted trim px");
		if (tinted == 0) {
			failures.add("worn: special voided lost vanilla's colors");
		}
		notes.add("worn quads per piece (texture@model): " + context.computeOnClient(mc -> new java.util.TreeMap<>(VoidedRenderer.LAST_WORN_QUADS).toString()));
		// Close-up and grazing views for review (z-fighting, leaks).
		look(world, origin, 0.5, 0.3, 1.9, 0f, 10f);
		wornShot(context, world, dir, "worn_red_voided_closeup", trim.apply(colored).apply(style));
		wornShot(context, world, dir, "worn_netherite_voided_closeup", trim.apply(netherite).apply(style));
		wornShot(context, world, dir, "worn_half_black_voided_closeup", trim.apply(halfBlack).apply(style));
		wornShot(context, world, dir, "worn_special_voided_closeup", trim.apply(special).apply(style));
		look(world, origin, 1.6, 0.4, 2.4, 70f, 10f);
		wornShot(context, world, dir, "worn_red_voided_grazing", trim.apply(colored).apply(style));
		look(world, origin, 0.5, 0.0, 0.0, 0f, 8f);

		// ---- item frame ----
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)).forEach(ArmorStand::discard);
			player.level().setBlockAndUpdate(origin.offset(0, 1, 3), Blocks.STONE.defaultBlockState());
			player.level().addFreshEntity(new ItemFrame(player.level(), origin.offset(0, 1, 2), Direction.NORTH));
		});
		PixelImage frameBare = frameShot(context, world, dir, "frame_chestplate_untrimmed", new ItemStack(Items.IRON_CHESTPLATE));
		PixelImage framePlain = frameShot(context, world, dir, "frame_chestplate_red_unstyled", trim.apply(colored).apply(none).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		PixelImage frameA = frameShot(context, world, dir, "frame_chestplate_red_voided_t0", trim.apply(colored).apply(style).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		context.waitTicks(40);
		PixelImage frameB = frameShot(context, world, dir, "frame_chestplate_red_voided_t1", trim.apply(colored).apply(style).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		frameShot(context, world, dir, "frame_chestplate_special_voided", trim.apply(special).apply(style).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		PixelImage dustA = frameShot(context, world, dir, "frame_dust_gold_voided_t0", dust(Optional.of(DustComposition.of(TrimMaterials.GOLD)), style));
		context.waitTicks(40);
		PixelImage dustB = frameShot(context, world, dir, "frame_dust_gold_voided_t1", dust(Optional.of(DustComposition.of(TrimMaterials.GOLD)), style));
		frameShot(context, world, dir, "frame_dust_special_voided", dust(Optional.empty(), style));
		requireOnlyOnTrim("item frame: red voided chestplate", frameBare, framePlain, frameA);
		requireDiffers("item frame: voided chestplate t0 vs t1", frameA, frameB);
		requireDiffers("item frame: voided dust t0 vs t1", dustA, dustB);

		// ---- dropped (review only) ----
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ItemFrame.class, player.getBoundingBox().inflate(8)).forEach(ItemFrame::discard);
			ItemEntity drop = new ItemEntity(player.level(), origin.getX() + 0.5, origin.getY() + 1.4, origin.getZ() + 1.2,
				trim.apply(colored).apply(style).apply(new ItemStack(Items.IRON_CHESTPLATE)), 0, 0, 0);
			drop.setNoGravity(true);
			drop.setNeverPickUp();
			player.level().addFreshEntity(drop);
		});
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
		shot(context, dir, "dropped_chestplate_red_voided");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8)).forEach(ItemEntity::discard);
		});

		// ---- held (review only) and inventory ----
		world.getServer().runCommand("gamemode survival @p");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.getInventory().setSelectedSlot(0);
			player.getInventory().setItem(0, trim.apply(colored).apply(style).apply(new ItemStack(Items.IRON_CHESTPLATE)));
			player.getInventory().setItem(9, trim.apply(colored).apply(style).apply(new ItemStack(Items.IRON_CHESTPLATE)));
			player.getInventory().setItem(10, trim.apply(special).apply(style).apply(new ItemStack(Items.IRON_LEGGINGS)));
			player.getInventory().setItem(11, dust(Optional.of(DustComposition.of(TrimMaterials.GOLD)), style));
			player.getInventory().setItem(12, dust(Optional.empty(), style));
			player.getInventory().setItem(13, trim.apply(colored).apply(none).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		});
		hud(context, true);
		context.waitTicks(10);
		shot(context, dir, "held_chestplate_red_voided");
		context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(5);
		int[] slots = context.computeOnClient(mc -> {
			int scale = (int) mc.getWindow().getGuiScale();
			int left = (mc.getWindow().getGuiScaledWidth() - 176) / 2;
			int top = (mc.getWindow().getGuiScaledHeight() - 166) / 2;
			return new int[] {(left + 7) * scale, (top + 83) * scale, 18 * scale, 18 * scale};
		});
		int slot = slots[2];
		PixelImage invA = shot(context, dir, "inventory_voided_t0");
		context.waitTicks(40);
		PixelImage invB = shot(context, dir, "inventory_voided_t1");
		for (int i = 0; i < 4; i++) {
			int[] r = {slots[0] + i * slot, slots[1], slot, slot};
			long differ = PixelImage.compareRegion(invA, r[0], r[1], invB, r[0], r[1], r[2], r[3]).mismatches();
			notes.add("inventory slot " + (9 + i) + " t0 vs t1: " + differ + " px differ");
			if (differ == 0) {
				failures.add("inventory slot " + (9 + i) + ": the Voided icon does not animate");
			}
		}
		int[] unstyled = {slots[0] + 4 * slot, slots[1], slot, slot};
		long still = PixelImage.compareRegion(invA, unstyled[0], unstyled[1], invB, unstyled[0], unstyled[1], unstyled[2], unstyled[3]).mismatches();
		if (still != 0) {
			failures.add("inventory: the unstyled chestplate changed between shots (" + still + " px)");
		}
		// Worn Voided in the inventory's entity preview (the GUI path the Dust Tuner's stand uses), for review against the
		// worn shots: same star size relative to the piece, no z-fighting.
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.setItemSlot(EquipmentSlot.HEAD, trim.apply(colored).apply(style).apply(new ItemStack(Items.IRON_HELMET)));
			player.setItemSlot(EquipmentSlot.CHEST, trim.apply(colored).apply(style).apply(new ItemStack(Items.IRON_CHESTPLATE)));
			player.setItemSlot(EquipmentSlot.LEGS, trim.apply(colored).apply(style).apply(new ItemStack(Items.IRON_LEGGINGS)));
			player.setItemSlot(EquipmentSlot.FEET, trim.apply(colored).apply(style).apply(new ItemStack(Items.IRON_BOOTS)));
		});
		context.waitTicks(10);
		shot(context, dir, "inventory_worn_voided_preview");
		context.setScreen(() -> null);
		notes.add("screenshots in " + dir);
	}

	private static void hud(ClientGameTestContext context, boolean shown) {
		context.runOnClient(mc -> {
			if (mc.gui.hud.isHidden() == shown) {
				mc.gui.hud.toggle();
			}
		});
	}

	private static void look(TestSingleplayerContext world, BlockPos origin, double dx, double dy, double dz, float yaw, float pitch) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.teleportTo(player.level(), origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz, Set.of(), yaw, pitch, false);
		});
	}

	private static ItemStack dust(Optional<DustComposition> composition, Optional<Holder<TrimStyle>> style) {
		ItemStack stack = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		composition.ifPresent(c -> stack.set(TrimsGaloreComponents.DUST.get(), c));
		style.ifPresent(s -> stack.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(s)));
		return stack;
	}

	// ---- shots ----------------------------------------------------------------------------------------------

	private PixelImage wornShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, String name,
		Function<ItemStack, ItemStack> trim) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			ArmorStand stand = player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(12)).get(0);
			stand.setItemSlot(EquipmentSlot.HEAD, trim.apply(new ItemStack(Items.IRON_HELMET)));
			stand.setItemSlot(EquipmentSlot.CHEST, trim.apply(new ItemStack(Items.IRON_CHESTPLATE)));
			stand.setItemSlot(EquipmentSlot.LEGS, trim.apply(new ItemStack(Items.IRON_LEGGINGS)));
			stand.setItemSlot(EquipmentSlot.FEET, trim.apply(new ItemStack(Items.IRON_BOOTS)));
		});
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
		return shot(context, dir, name);
	}

	private PixelImage frameShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, String name, ItemStack item) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ItemFrame.class, player.getBoundingBox().inflate(8)).get(0).setItem(item.copy(), false);
		});
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
		return shot(context, dir, name);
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

	// ---- checks ---------------------------------------------------------------------------------------------

	/**
	 * {@code styled} may differ from {@code plain} (the unstyled trim) only where the trim is ({@code plain} differs
	 * from {@code untrimmed}), up to {@link #OFF_TRIM_TOLERANCE}; and must differ somewhere.
	 */
	private void requireOnlyOnTrim(String what, PixelImage untrimmed, PixelImage plain, PixelImage styled) {
		long trimPx = 0, inside = 0, outside = 0;
		for (int i = 0; i < plain.argb().length; i++) {
			boolean onTrim = plain.argb()[i] != untrimmed.argb()[i];
			boolean changed = styled.argb()[i] != plain.argb()[i];
			trimPx += onTrim ? 1 : 0;
			if (changed) {
				if (onTrim) {
					inside++;
				} else {
					outside++;
				}
			}
		}
		notes.add(what + ": " + inside + " px changed on the trim (" + trimPx + " trim px), " + outside + " off it");
		if (inside == 0) {
			failures.add(what + ": the trim did not change");
		}
		if (outside > trimPx * OFF_TRIM_TOLERANCE) {
			failures.add(what + ": " + outside + " px changed off the trim");
		}
	}

	/** {@code styled}'s trim pixels (where {@code drawn} differs from {@code plain}) satisfy {@code rule}. */
	private void requireTrimPixels(String what, PixelImage plain, PixelImage drawn, PixelImage styled, IntPredicate rule) {
		long trimPx = countTrimPixels(plain, drawn, styled, argb -> true);
		long missed = countTrimPixels(plain, drawn, styled, rule.negate());
		notes.add(what + ": " + missed + " of " + trimPx + " trim px miss");
		if (trimPx == 0 || missed > trimPx * HUE_TOLERANCE) {
			failures.add(what + ": " + missed + " of " + trimPx + " trim px miss");
		}
	}

	private static long countTrimPixels(PixelImage plain, PixelImage drawn, PixelImage styled, IntPredicate counted) {
		long n = 0;
		for (int i = 0; i < plain.argb().length; i++) {
			if (drawn.argb()[i] != plain.argb()[i] && counted.test(styled.argb()[i])) {
				n++;
			}
		}
		return n;
	}

	private static int brightest(int argb) {
		return Math.max((argb >> 16) & 0xFF, Math.max((argb >> 8) & 0xFF, argb & 0xFF));
	}

	private static int spread(int argb) {
		return brightest(argb) - Math.min((argb >> 16) & 0xFF, Math.min((argb >> 8) & 0xFF, argb & 0xFF));
	}

	private void requireDiffers(String what, PixelImage a, PixelImage b) {
		long mismatches = PixelImage.compareRegion(a, 0, 0, b, 0, 0, a.width(), a.height()).mismatches();
		notes.add(what + ": " + mismatches + " px differ");
		if (mismatches == 0) {
			failures.add(what + ": must differ");
		}
	}
}
