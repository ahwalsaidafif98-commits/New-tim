package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingMask;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParams;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.level.block.Blocks;

/**
 * Acceptance of the procedural twinkling overlay pass ({@code TwinklingMask}, never repeating), at midnight with no
 * block light.
 *
 * <ul>
 *   <li>Worn (armor stand, a vivid red {@code Colors} trim on iron so trim pixels stand out): twinkling shots at
 *       different times differ, and every pixel a twinkling shot changes against the unstyled trim lies on the
 *       trim (where the unstyled trim differs from untrimmed armor).</li>
 *   <li>Item frame (the FIXED item path held and dropped items share) and inventory icons: twinkling chestplate and
 *       dust differ between two times (the GUI item cache must redraw them).</li>
 *   <li>No texture churn: rendering many hundreds of steps (nothing repeats) builds no new texture (each overlay
 *       texture is repainted in place) and the cache stays far under its byte budget; after a resource reload it
 *       holds 0 bytes and, a tick later, 0 texture ids.</li>
 *   <li>Playtest crash report: a custom Twinkling set on an armor stand, then the player puts on a helmet (world and
 *       inventory screen) and keeps swapping it, over a few hundred ticks on the live clock.</li>
 * </ul>
 * Screenshots go to {@code twinkling-screenshots/}. Local only, like the other client GameTests.
 */
public class TwinklingClientGameTest implements FabricClientGameTest {
	private static final TrimPalette RED = TrimPalette.of(
		0xFFFFA0A0, 0xFFFF7070, 0xFFF04848, 0xFFD83030, 0xFFC02020, 0xFFA01414, 0xFF800C0C, 0xFF600808);
	private static final DustComposition GOLD = DustComposition.of(TrimMaterials.GOLD);
	/** Worn armor overlay textures (humanoid and leggings layers): 64x32 each. */
	private static final long WORN_FRAME_BYTES = 2L * 64 * 32 * 4;

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	private record Styles(Holder<TrimPattern> sentry, Holder<TrimStyle> twinkling) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			try {
				run(context, world);
			} finally {
				StyleRenderer.overrideClock(null);
				context.runOnClient(mc -> CustomTrimTextures.cache().clear());
			}
		}
		String report = String.join("; ", notes);
		System.out.println("[Twinkling] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Twinkling rendering FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("twinkling-screenshots");
		Styles styles = world.getServer().computeOnServer(s -> new Styles(
			s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY),
			s.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id("twinkling")))));
		if (!(styles.twinkling().value().effect() instanceof StyleEffect.Twinkling effect) || !effect.equals(new StyleEffect.Twinkling())) {
			throw new AssertionError("trimsgalore:twinkling is not the default procedural twinkling: " + styles.twinkling().value().effect());
		}
		TwinklingMask mask = TwinklingMask.of(effect.sparklesPerTick(), effect.sparkleTicks());
		notes.add("mask: " + mask + ", cycle " + mask.cycleTicks() + " ticks");
		Optional<Holder<TrimStyle>> none = Optional.empty();
		Optional<Holder<TrimStyle>> twinkling = Optional.of(styles.twinkling());
		Function<Optional<Holder<TrimStyle>>, Function<ItemStack, ItemStack>> trim = style -> stack -> {
			stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(styles.sentry(), new PaletteSource.Colors(RED), style));
			return stack;
		};
		Function<Optional<Holder<TrimStyle>>, ItemStack> dust = style -> {
			ItemStack stack = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
			stack.set(TrimsGaloreComponents.DUST.get(), GOLD);
			style.ifPresent(s -> stack.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(s)));
			return stack;
		};

		// Dark scene (as StyleClientGameTest): midnight, clear, spectator, an armor stand 3 blocks ahead.
		world.getServer().runCommand("time set midnight");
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
		context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});

		// ---- worn armor ----
		StyleRenderer.overrideClock(0.0);
		PixelImage untrimmed = wornShot(context, world, dir, "worn_untrimmed", stack -> stack);
		int[] stand = {untrimmed.width() * 38 / 100, untrimmed.height() * 30 / 100, untrimmed.width() * 24 / 100, untrimmed.height() * 52 / 100};
		PixelImage plain = wornShot(context, world, dir, "worn_red_unstyled", trim.apply(none));
		boolean[] trimMask = differing(stand, untrimmed, plain);
		long trimPixels = count(trimMask);
		notes.add("worn: " + trimPixels + " trim px on screen");
		if (trimPixels < 100) {
			failures.add("worn: the unstyled trim changes only " + trimPixels + " px");
		}
		List<PixelImage> sequence = new ArrayList<>();
		for (int t = 0; t < 12; t += 3) {
			StyleRenderer.overrideClock((double) t);
			PixelImage shot = wornShot(context, world, dir, "worn_red_twinkling_t" + String.format("%02d", t), trim.apply(twinkling));
			sequence.add(shot);
			requireOnlyOnTrim("worn: twinkling t=" + t, stand, trimMask, plain, shot);
		}
		requireDiffers("worn: twinkling t=0 vs t=3", stand, sequence.get(0), sequence.get(1));
		requireDiffers("worn: twinkling t=3 vs t=6", stand, sequence.get(1), sequence.get(2));
		// Same step, same picture: the overlay depends only on the clock (every viewer sees the same sparkles).
		StyleRenderer.overrideClock(0.0);
		requireIdentical("worn: twinkling t=0 again", stand, sequence.get(0),
			wornShot(context, world, dir, "worn_red_twinkling_again", trim.apply(twinkling)));

		// ---- lifted sparkles on a dark palette (netherite) and special (opal) Twinkling, for review ----
		for (int t : new int[] {0, 3, 6}) {
			StyleRenderer.overrideClock((double) t);
			for (Object[] look : new Object[][] {
				{"netherite", new PaletteSource.Ref(net.minecraft.resources.Identifier.withDefaultNamespace("trim/netherite"))},
				{"opal", new PaletteSource.None()}}) {
				PaletteSource source = (PaletteSource) look[1];
				PixelImage shot = wornShot(context, world, dir, "worn_" + look[0] + "_twinkling_t" + String.format("%02d", t), stack -> {
					stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(styles.sentry(), source, twinkling));
					return stack;
				});
				requireOnlyOnTrim("worn: " + look[0] + " twinkling t=" + t, stand, trimMask, plain, shot);
			}
		}
		StyleRenderer.overrideClock(0.0);

		// ---- no texture churn: nothing repeats, so step through many hundreds of steps, then check the cache ----
		int ticks = 600; // half-tick clock steps, each a new overlay frame
		long buildsBefore = textureBuilds(context);
		for (int t = 0; t < ticks; t++) {
			StyleRenderer.overrideClock(100 + t * 0.5);
			context.waitTick();
		}
		long[] afterFrames = cacheStats(context);
		notes.add("cache after " + ticks + " new steps: " + afterFrames[0] + " B in " + afterFrames[1]
			+ " textures (budget " + afterFrames[2] + " B)");
		long liveBound = WORN_FRAME_BYTES + 128 * 1024; // one overlay texture per worn layer + trim textures
		long built = textureBuilds(context) - buildsBefore;
		notes.add("texture builds over " + ticks + " new steps: " + built);
		if (built != 0) {
			failures.add("new overlay steps must repaint in place, but built " + built + " textures");
		}
		if (afterFrames[0] > afterFrames[2] || afterFrames[0] > liveBound) {
			failures.add("cache not bounded over many steps: " + afterFrames[0] + " B (bound " + liveBound + ", budget " + afterFrames[2] + ")");
		}
		if (afterFrames[0] < WORN_FRAME_BYTES) {
			failures.add("cache holds no overlay textures: " + afterFrames[0] + " B");
		}

		// ---- in the world: item frame (the FIXED item path held and dropped items share) ----
		StyleRenderer.overrideClock(0.0);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)).forEach(ArmorStand::discard);
			player.level().setBlockAndUpdate(origin.offset(0, 1, 3), Blocks.STONE.defaultBlockState());
			player.level().addFreshEntity(new ItemFrame(player.level(), origin.offset(0, 1, 2), Direction.NORTH));
		});
		int[] center = {untrimmed.width() * 35 / 100, untrimmed.height() * 20 / 100, untrimmed.width() * 30 / 100, untrimmed.height() * 60 / 100};
		PixelImage frameArmor0 = frameShot(context, world, dir, "frame_chestplate_twinkling_t00", trim.apply(twinkling).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		PixelImage frameDust0 = frameShot(context, world, dir, "frame_dust_twinkling_t00", dust.apply(twinkling));
		StyleRenderer.overrideClock(5.0);
		PixelImage frameArmor5 = frameShot(context, world, dir, "frame_chestplate_twinkling_t05", trim.apply(twinkling).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		PixelImage frameDust5 = frameShot(context, world, dir, "frame_dust_twinkling_t05", dust.apply(twinkling));
		requireDiffers("item frame: twinkling chestplate t=0 vs t=5", center, frameArmor0, frameArmor5);
		requireDiffers("item frame: twinkling dust t=0 vs t=5", center, frameDust0, frameDust5);

		// ---- inventory icons ----
		world.getServer().runCommand("gamemode survival @p");
		context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		context.getInput().setCursorPos(2, 2);
		int[] slots = context.computeOnClient(mc -> {
			int scale = (int) mc.getWindow().getGuiScale();
			int left = (mc.getWindow().getGuiScaledWidth() - 176) / 2;
			int top = (mc.getWindow().getGuiScaledHeight() - 166) / 2;
			return new int[] {(left + 7) * scale, (top + 83) * scale, 38 * scale, 18 * scale}; // inventory slots 9 and 10
		});
		int[] armorSlot = {slots[0], slots[1], slots[2] / 2, slots[3]};
		int[] dustSlot = {slots[0] + slots[2] / 2, slots[1], slots[2] / 2, slots[3]};
		StyleRenderer.overrideClock(0.0);
		PixelImage gui0 = guiShot(context, world, dir, "inventory_twinkling_t00", trim.apply(twinkling), dust.apply(twinkling));
		StyleRenderer.overrideClock(5.0);
		PixelImage gui5 = guiShot(context, world, dir, "inventory_twinkling_t05", trim.apply(twinkling), dust.apply(twinkling));
		requireDiffers("inventory: twinkling chestplate icon t=0 vs t=5", armorSlot, gui0, gui5);
		requireDiffers("inventory: twinkling dust icon t=0 vs t=5", dustSlot, gui0, gui5);
		PixelImage guiPlain = guiShot(context, world, dir, "inventory_unstyled", trim.apply(none), dust.apply(none));
		requireDiffers("inventory: twinkling vs unstyled icons", slots, gui5, guiPlain);

		crashReport(context, world, dir, styles, origin);

		// ---- reload: nothing styled on screen, then every cached texture must be released ----
		context.setScreen(() -> null);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.getInventory().clearContent();
			player.level().getEntitiesOfClass(ItemFrame.class, player.getBoundingBox().inflate(8)).forEach(ItemFrame::discard);
		});
		context.waitTicks(5);
		long[] beforeReload = cacheStats(context);
		CompletableFuture<Void> reload = context.computeOnClient(Minecraft::reloadResourcePacks);
		context.waitFor(mc -> reload.isDone(), 20 * 120);
		context.waitTicks(2); // retired textures close at the end of a tick
		long[] afterReload = cacheStats(context);
		notes.add("cache before reload " + beforeReload[0] + " B / " + beforeReload[1] + " textures, after "
			+ afterReload[0] + " B / " + afterReload[1] + " textures / " + afterReload[3] + " ids");
		if (beforeReload[0] == 0) {
			failures.add("reload check is vacuous: the cache was already empty");
		}
		if (afterReload[0] != 0 || afterReload[1] != 0 || afterReload[3] != 0) {
			failures.add("reload must release every texture: " + afterReload[0] + " B, " + afterReload[1] + " entries, "
				+ afterReload[3] + " ids left");
		}
		notes.add("screenshots in " + dir);
	}

	/**
	 * The reported crash: a custom Twinkling set on an armor stand, then the player puts on a Twinkling helmet. Real
	 * use key, third person, then the inventory screen, swapping helmets so textures are built and dropped while drawn.
	 * Runs on the live clock; a steady stretch must build no texture.
	 */
	private void crashReport(ClientGameTestContext context, TestSingleplayerContext world, Path dir, Styles styles, BlockPos origin) {
		context.setScreen(() -> null);
		StyleRenderer.overrideClock(null);
		Function<String, Function<ItemStack, ItemStack>> custom = color -> stack -> {
			stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(new PatternSource.Vanilla(styles.sentry()),
				new PaletteSource.Colors(RED), Optional.of(styles.twinkling()), false, Optional.of(new StyleParams(Map.of(
					"color", new StyleParams.Value.Text(color), "size", new StyleParams.Value.Text("bloom"),
					"sparkles_per_tick", new StyleParams.Value.Num(64))))));
			return stack;
		};
		world.getServer().runCommand("gamemode creative @p");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.getInventory().clearContent();
			player.level().getEntitiesOfClass(ItemFrame.class, player.getBoundingBox().inflate(8)).forEach(ItemFrame::discard);
			player.level().setBlockAndUpdate(origin.offset(0, 1, 3), Blocks.AIR.defaultBlockState());
			ArmorStand stand = new ArmorStand(player.level(), origin.getX() + 1.5, origin.getY(), origin.getZ() + 1.5);
			stand.setNoGravity(true);
			stand.setYRot(180f);
			stand.setItemSlot(EquipmentSlot.HEAD, custom.apply("random").apply(new ItemStack(Items.IRON_HELMET)));
			stand.setItemSlot(EquipmentSlot.CHEST, custom.apply("random").apply(new ItemStack(Items.IRON_CHESTPLATE)));
			stand.setItemSlot(EquipmentSlot.LEGS, custom.apply("under").apply(new ItemStack(Items.IRON_LEGGINGS)));
			stand.setItemSlot(EquipmentSlot.FEET, custom.apply("lightest").apply(new ItemStack(Items.IRON_BOOTS)));
			player.level().addFreshEntity(stand);
			player.getInventory().setSelectedSlot(0);
			player.getInventory().setItem(0, custom.apply("random").apply(new ItemStack(Items.IRON_HELMET)));
			player.containerMenu.broadcastChanges();
		});
		context.runOnClient(mc -> {
			mc.player.getInventory().setSelectedSlot(0);
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		});
		context.waitTicks(40);
		world.getConnection().waitForChunksRender();
		shot(context, dir, "crash_report_stand_only");
		context.getInput().pressKey(options -> options.keyUse); // put the helmet on
		context.waitTicks(20);
		if (!context.computeOnClient(mc -> mc.player.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET))) {
			failures.add("crash report: the use key did not equip the helmet");
		}
		shot(context, dir, "crash_report_helmet_on");

		long start = textureBuilds(context);
		context.waitTicks(200);
		long steady = textureBuilds(context) - start;
		notes.add("crash report: " + steady + " texture builds over 200 live ticks (10 s) with a Twinkling stand set and helmet");
		if (steady != 0) {
			failures.add("steady Twinkling built " + steady + " textures over 200 ticks");
		}

		context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		context.waitTicks(40);
		shot(context, dir, "crash_report_inventory");
		// Swap helmets (new streams, plus a reload-style drop of every texture) while everything is on screen.
		String[] colors = {"lightest", "palette", "random", "under", "white"};
		for (int i = 0; i < 20; i++) {
			String color = colors[i % colors.length];
			boolean on = i % 4 != 3;
			world.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().get(0);
				player.setItemSlot(EquipmentSlot.HEAD, on ? custom.apply(color).apply(new ItemStack(Items.IRON_HELMET)) : ItemStack.EMPTY);
			});
			context.waitTicks(5);
			if (i % 7 == 6) {
				context.runOnClient(mc -> CustomTrimTextures.cache().clear());
			}
		}
		context.setScreen(() -> null);
		context.waitTicks(40);
		long[] stats = cacheStats(context);
		notes.add("crash report: survived; cache " + stats[0] + " B / " + stats[1] + " textures / " + stats[3] + " ids");
		if (stats[3] != stats[1]) {
			failures.add("crash report: " + stats[3] + " texture ids live for " + stats[1] + " textures");
		}
		shot(context, dir, "crash_report_end");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)).forEach(ArmorStand::discard);
			player.getInventory().clearContent();
		});
		StyleRenderer.overrideClock(0.0);
	}

	private static long textureBuilds(ClientGameTestContext context) {
		return context.computeOnClient(mc -> CustomTrimTextures.cache().textureBuilds());
	}

	/** {bytes, entries, maxBytes, live texture ids} of the shared cache, read on the render thread. */
	private static long[] cacheStats(ClientGameTestContext context) {
		return context.computeOnClient(mc -> {
			CustomTrimTextureCache cache = CustomTrimTextures.cache();
			return new long[] {cache.bytes(), cache.size(), cache.maxBytes(), cache.liveTextureIds()};
		});
	}

	// ---- shots ----------------------------------------------------------------------------------------------

	private PixelImage wornShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, String name,
		Function<ItemStack, ItemStack> trim) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			ArmorStand stand = player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)).get(0);
			stand.setItemSlot(EquipmentSlot.CHEST, trim.apply(new ItemStack(Items.IRON_CHESTPLATE)));
			stand.setItemSlot(EquipmentSlot.LEGS, trim.apply(new ItemStack(Items.IRON_LEGGINGS)));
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

	private PixelImage guiShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, String name,
		Function<ItemStack, ItemStack> trim, ItemStack dust) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.getInventory().setItem(9, trim.apply(new ItemStack(Items.IRON_CHESTPLATE)));
			player.getInventory().setItem(10, dust.copy());
		});
		context.waitTicks(10);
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

	/** Per pixel of region {@code r} (row-major): whether {@code a} and {@code b} differ there. */
	private static boolean[] differing(int[] r, PixelImage a, PixelImage b) {
		boolean[] out = new boolean[r[2] * r[3]];
		for (int y = 0; y < r[3]; y++) {
			for (int x = 0; x < r[2]; x++) {
				int i = (r[1] + y) * a.width() + r[0] + x;
				out[y * r[2] + x] = a.argb()[i] != b.argb()[i];
			}
		}
		return out;
	}

	private static long count(boolean[] mask) {
		long n = 0;
		for (boolean b : mask) {
			if (b) {
				n++;
			}
		}
		return n;
	}

	/** {@code styled} may differ from {@code plain} only on {@code trimMask} pixels, and must differ on some. */
	private void requireOnlyOnTrim(String what, int[] r, boolean[] trimMask, PixelImage plain, PixelImage styled) {
		boolean[] changed = differing(r, plain, styled);
		long inside = 0;
		long outside = 0;
		for (int i = 0; i < changed.length; i++) {
			if (changed[i]) {
				if (trimMask[i]) {
					inside++;
				} else {
					outside++;
				}
			}
		}
		notes.add(what + ": " + inside + " px sparkle on the trim, " + outside + " off it");
		if (outside != 0) {
			failures.add(what + ": " + outside + " px changed outside the trim");
		}
		if (inside == 0) {
			failures.add(what + ": no sparkle on the trim");
		}
	}

	private void requireIdentical(String what, int[] r, PixelImage a, PixelImage b) {
		PixelImage.Diff diff = PixelImage.compareRegion(a, r[0], r[1], b, r[0], r[1], r[2], r[3]);
		notes.add(what + ": " + diff.describe());
		if (!diff.identical()) {
			failures.add(what + ": must be identical, " + diff.describe());
		}
	}

	private void requireDiffers(String what, int[] r, PixelImage a, PixelImage b) {
		long mismatches = PixelImage.compareRegion(a, r[0], r[1], b, r[0], r[1], r[2], r[3]).mismatches();
		notes.add(what + ": " + mismatches + " px differ");
		if (mismatches == 0) {
			failures.add(what + ": must differ");
		}
	}
}
