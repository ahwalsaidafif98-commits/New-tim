package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.LavaAnimations;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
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
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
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
 * Gateway (nether portal look, {@code animated_texture} on {@code block/nether_portal}, light 11): worn colored and
 * special trims at two times differ, only trim pixels change against the unstyled trim, and an item frame shows
 * it. Screenshots go to {@code gateway-screenshots/}. Local only, like the other client GameTests.
 */
public class GatewayClientGameTest implements FabricClientGameTest {
	private static final TrimPalette RED = TrimPalette.of(
		0xFFFFA0A0, 0xFFFF7070, 0xFFF04848, 0xFFD83030, 0xFFC02020, 0xFFA01414, 0xFF800C0C, 0xFF600808);

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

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
		System.out.println("[Gateway] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Gateway rendering FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("gateway-screenshots");
		Holder<TrimPattern> sentry = world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY));
		Holder<TrimStyle> gateway = world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id("gateway"))));
		if (!(gateway.value().effect() instanceof StyleEffect.AnimatedTexture effect)
			|| !effect.source().equals(Identifier.withDefaultNamespace("block/nether_portal")) || effect.light() != 11) {
			failures.add("trimsgalore:gateway is not animated_texture on the nether portal at light 11: " + gateway.value().effect());
		}
		LavaAnimation portal = context.computeOnClient(mc ->
			LavaAnimations.get(Identifier.withDefaultNamespace("block/nether_portal")).orElseThrow());
		notes.add("nether_portal " + portal.width() + "x" + portal.height() + ", " + portal.frameCount() + " frames, " + portal.cycleTicks() + " ticks");
		Optional<Holder<TrimStyle>> none = Optional.empty();
		Optional<Holder<TrimStyle>> style = Optional.of(gateway);
		Function<PaletteSource, Function<Optional<Holder<TrimStyle>>, Function<ItemStack, ItemStack>>> trim = palette -> st -> stack -> {
			stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(sentry, palette, st));
			return stack;
		};
		PaletteSource colored = new PaletteSource.Colors(RED);
		PaletteSource special = new PaletteSource.None();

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

		// ---- worn: colored ----
		StyleRenderer.overrideClock(0.0);
		PixelImage untrimmed = wornShot(context, world, dir, "worn_untrimmed_night", stack -> stack);
		int[] stand = {untrimmed.width() * 38 / 100, untrimmed.height() * 30 / 100, untrimmed.width() * 24 / 100, untrimmed.height() * 52 / 100};
		PixelImage plain = wornShot(context, world, dir, "worn_red_unstyled_night", trim.apply(colored).apply(none));
		boolean[] trimMask = differing(stand, untrimmed, plain);
		if (count(trimMask) < 100) {
			failures.add("worn: the unstyled trim changes only " + count(trimMask) + " px");
		}
		PixelImage red0 = wornShot(context, world, dir, "worn_red_gateway_night_t00", trim.apply(colored).apply(style));
		StyleRenderer.overrideClock(5.0);
		PixelImage red5 = wornShot(context, world, dir, "worn_red_gateway_night_t05", trim.apply(colored).apply(style));
		requireOnlyOnTrim("worn: colored gateway t=0", stand, trimMask, plain, red0);
		requireOnlyOnTrim("worn: colored gateway t=5", stand, trimMask, plain, red5);
		requireDiffers("worn: colored gateway t=0 vs t=5", stand, red0, red5);

		// ---- worn: special (the preset: the portal's own colors as a palette) ----
		StyleRenderer.overrideClock(0.0);
		PixelImage raw0 = wornShot(context, world, dir, "worn_special_gateway_night_t00", trim.apply(special).apply(style));
		StyleRenderer.overrideClock(5.0);
		PixelImage raw5 = wornShot(context, world, dir, "worn_special_gateway_night_t05", trim.apply(special).apply(style));
		requireDiffers("worn: special gateway t=0 vs t=5", stand, raw0, raw5);
		requireDiffers("worn: special vs colored gateway at t=5", stand, raw5, red5);
		requireOnlyOnTrim("worn: special gateway t=0 vs unstyled", stand, trimMask, plain, raw0);
		notes.add(String.format("gateway trim luminance at night %.1f (unstyled %.1f)",
			meanLuminance(stand, differing(stand, plain, red0), red0), meanLuminance(stand, trimMask, plain)));

		// ---- item frame (the item path held and dropped items share) ----
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)).forEach(ArmorStand::discard);
			player.level().setBlockAndUpdate(origin.offset(0, 1, 3), Blocks.STONE.defaultBlockState());
			player.level().addFreshEntity(new ItemFrame(player.level(), origin.offset(0, 1, 2), Direction.NORTH));
		});
		int[] center = {untrimmed.width() * 35 / 100, untrimmed.height() * 20 / 100, untrimmed.width() * 30 / 100, untrimmed.height() * 60 / 100};
		StyleRenderer.overrideClock(0.0);
		PixelImage frame0 = frameShot(context, world, dir, "frame_chestplate_gateway_t00", trim.apply(colored).apply(style).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		PixelImage frameDust0 = frameShot(context, world, dir, "frame_dust_gateway_t00", dust(style));
		PixelImage framePlain = frameShot(context, world, dir, "frame_chestplate_unstyled", trim.apply(colored).apply(none).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		StyleRenderer.overrideClock(5.0);
		PixelImage frame5 = frameShot(context, world, dir, "frame_chestplate_gateway_t05", trim.apply(colored).apply(style).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		PixelImage frameDust5 = frameShot(context, world, dir, "frame_dust_gateway_t05", dust(style));
		requireDiffers("item frame: gateway chestplate t=0 vs t=5", center, frame0, frame5);
		requireDiffers("item frame: gateway dust t=0 vs t=5", center, frameDust0, frameDust5);
		requireDiffers("item frame: gateway vs unstyled chestplate", center, frame0, framePlain);
		notes.add("screenshots in " + dir);
	}

	private static ItemStack dust(Optional<Holder<TrimStyle>> style) {
		ItemStack stack = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		stack.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(TrimMaterials.GOLD));
		style.ifPresent(s -> stack.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(s)));
		return stack;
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

	/** Mean Rec.709 luminance (0..255) of the {@code mask} pixels of region {@code r}. */
	private static double meanLuminance(int[] r, boolean[] mask, PixelImage image) {
		double sum = 0;
		long n = 0;
		for (int y = 0; y < r[3]; y++) {
			for (int x = 0; x < r[2]; x++) {
				if (mask[y * r[2] + x]) {
					int argb = image.argb()[(r[1] + y) * image.width() + r[0] + x];
					sum += 0.2126 * ((argb >> 16) & 0xFF) + 0.7152 * ((argb >> 8) & 0xFF) + 0.0722 * (argb & 0xFF);
					n++;
				}
			}
		}
		return n == 0 ? 0 : sum / n;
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
		notes.add(what + ": " + inside + " px changed on the trim, " + outside + " off it");
		if (outside != 0) {
			failures.add(what + ": " + outside + " px changed outside the trim");
		}
		if (inside == 0) {
			failures.add(what + ": the trim did not change");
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
