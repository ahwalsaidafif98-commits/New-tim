package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedPipeline;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.StyleParams.Value;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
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
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/**
 * Dust Tuner step 2b, one look: a player wears four pieces with non-default {@code style_params}, one style each (helmet:
 * Pulsing loop + linear; chestplate: Twinkling blink + bloom + random colors + world light; leggings: Voided layers 4-9, 2x scale, 3x
 * stars, anchored to the armor; boots: Echoing palette blooms, idle pulse 20, 4x breathing, no footstep blooms), seen from
 * the front. Light assertions (the pipeline compiled, the styled shot differs from the plain one and from itself a
 * moment later); the screenshot ({@code tuner-step2b-screenshots/worn_four_styles.png}) is for review by eye.
 * Local only, like the other client GameTests.
 */
public class TunerStep2bClientGameTest implements FabricClientGameTest {
	private static final TrimPalette BLUE = TrimPalette.of(
		0xFFB8E0FF, 0xFF8CC4F5, 0xFF63A5E6, 0xFF4486D0, 0xFF2D68B0, 0xFF1F4C8C, 0xFF143468, 0xFF0B2044);
	private static final TrimPalette GOLD = TrimPalette.of(
		0xFFFFFD90, 0xFFECD93F, 0xFFDEB12D, 0xFFB16712, 0xFFA0450A, 0xFF803503, 0xFF712D00, 0xFF572300);

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			try {
				run(context, world);
			} finally {
				StyleRenderer.overrideClock(null);
				context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			}
		}
		String report = String.join("; ", notes);
		System.out.println("[TunerStep2b] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Tuner 2b FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private static StyleParams params(Object... pairs) {
		TreeMap<String, Value> out = new TreeMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			out.put((String) pairs[i], pairs[i + 1] instanceof String t ? new Value.Text(t) : new Value.Num(((Number) pairs[i + 1]).doubleValue()));
		}
		return new StyleParams(out);
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("tuner-step2b-screenshots");
		Holder<TrimPattern> sentry = world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY));
		Holder<TrimStyle> pulsing = style(world, "pulsing");
		Holder<TrimStyle> twinkling = style(world, "twinkling");
		Holder<TrimStyle> voided = style(world, "voided");
		Holder<TrimStyle> echoing = style(world, "echoing");
		PatternSource pattern = new PatternSource.Vanilla(sentry);

		ItemStack helmet = trimmed(Items.IRON_HELMET, pattern, new PaletteSource.Colors(BLUE), pulsing,
			params("past_darkest", "loop", "smooth", 0, "period_ticks", 60));
		ItemStack chest = trimmed(Items.IRON_CHESTPLATE, pattern, new PaletteSource.Colors(GOLD), twinkling,
			params("shape", "blink", "size", "bloom", "color", "random", "glow", 0, "sparkles_per_tick", 40, "sparkle_ticks", 14));
		ItemStack legs = trimmed(Items.IRON_LEGGINGS, pattern, new PaletteSource.Colors(BLUE), voided,
			params("star_scale", 2, "layer_min", 4, "layer_max", 9, "star_speed", 3, "anchor", "armor", "brightness", 3));
		ItemStack boots = trimmed(Items.IRON_BOOTS, pattern, new PaletteSource.Colors(GOLD), echoing,
			params("bloom_color", "palette", "bloom_shade", 2, "idle_pulse_ticks", 20, "breathing_speed", 4, "bloom_footsteps", 0));
		for (ItemStack stack : List.of(helmet, chest, legs, boots)) {
			TrimsGaloreTrim trim = stack.get(TrimsGaloreComponents.TRIM.get());
			if (trim == null || trim.styleParams().isEmpty() || trim.styleParams().get().values().isEmpty()) {
				failures.add(stack.getItem() + ": the style params did not survive the component (sanitized away)");
			}
		}

		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("weather clear");
		world.getServer().runCommand("gamemode survival @p");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			double x = Math.floor(player.getX()) + 0.5;
			double z = Math.floor(player.getZ()) + 0.5;
			player.teleportTo(player.level(), x, player.getY(), z, Set.of(), 0f, 0f, false);
		});
		context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
			mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
		});

		// Plain baseline: the same four pieces with no trims.
		equip(world, new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS),
			new ItemStack(Items.IRON_BOOTS));
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
		StyleRenderer.overrideClock(30.0);
		PixelImage plain = shot(context, dir, "worn_four_plain");

		equip(world, helmet, chest, legs, boots);
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
		StyleRenderer.overrideClock(30.0);
		PixelImage styled = shot(context, dir, "worn_four_styles");
		StyleRenderer.overrideClock(47.0);
		PixelImage later = shot(context, dir, "worn_four_styles_later");

		if (!context.computeOnClient(mc -> VoidedPipeline.ensureCompiled())) {
			failures.add("the Voided pipeline (with the patched vertex shader) did not compile");
		}
		requireDiffers("styled vs plain armor", plain, styled);
		requireDiffers("styled at t=30 vs t=47", styled, later);
		notes.add("screenshot: " + dir.resolve("worn_four_styles.png"));
	}

	private static Holder<TrimStyle> style(TestSingleplayerContext world, String path) {
		return world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(path))));
	}

	private static ItemStack trimmed(net.minecraft.world.item.Item item, PatternSource pattern, PaletteSource palette,
		Holder<TrimStyle> style, StyleParams params) {
		ItemStack stack = new ItemStack(item);
		stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern, palette, Optional.of(style), false, Optional.of(params)).sanitized());
		return stack;
	}

	private static void equip(TestSingleplayerContext world, ItemStack head, ItemStack chest, ItemStack legs, ItemStack feet) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.setItemSlot(EquipmentSlot.HEAD, head.copy());
			player.setItemSlot(EquipmentSlot.CHEST, chest.copy());
			player.setItemSlot(EquipmentSlot.LEGS, legs.copy());
			player.setItemSlot(EquipmentSlot.FEET, feet.copy());
		});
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

	private void requireDiffers(String what, PixelImage a, PixelImage b) {
		long mismatches = PixelImage.compareRegion(a, 0, 0, b, 0, 0, a.width(), a.height()).mismatches();
		notes.add(what + ": " + mismatches + " px differ");
		if (mismatches == 0) {
			failures.add(what + ": must differ");
		}
	}
}
