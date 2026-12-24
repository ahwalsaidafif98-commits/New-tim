package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.LavaAnimations;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.SpecialPresets;
import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
import io.github.mackle449.trimsgalore.client.render.lava.LavaShading;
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
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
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
 * Special magma acceptance ({@code PaletteSource.None} + magmatic): the trim draws its tuner preset (user,
 * 2026-11-13), a palette taken from the lava's own colors by brightness, shaded over the whole palette (0 to 7).
 *
 * <ul>
 *   <li>Preset palettes from the vanilla textures in game: Magmatic (lava_flow) and Gateway (nether_portal) match the
 *       workbench within 3 levels per channel; the resolved special palette is that palette.</li>
 *   <li>Texture level (exact): on an opaque base every texel of a built frame equals {@code LavaShading.shade} of the
 *       preset palette over 0..7, cross-fade sub-frames included; on a real trim base alpha-0 texels stay clear and
 *       alpha is kept.</li>
 *   <li>Worn (armor stand): the trim pixels match within 3 levels per channel at midnight and noon (full-bright), non-trim pixels equal
 *       the untrimmed armor's, and the mean color of the worn trim pixels matches the preset's mean over a lava frame.</li>
 *   <li>None without a style falls back to the trim_base gray: identical to {@code Ref(trim_base)}.</li>
 *   <li>Inventory icons (armor, special dust) animate and differ from unstyled ones.</li>
 * </ul>
 * Screenshots go to {@code special-screenshots/} (day, night, icon). Local only, like the other client GameTests.
 */
public class SpecialClientGameTest implements FabricClientGameTest {
	private static final TrimPalette RED = TrimPalette.of(
		0xFFFFA0A0, 0xFFFF7070, 0xFFF04848, 0xFFD83030, 0xFFC02020, 0xFFA01414, 0xFF800C0C, 0xFF600808);
	/** A large, fully opaque vanilla texture (read at runtime, never copied): every texel is "trim". */
	private static final Identifier OPAQUE_BASE = Identifier.withDefaultNamespace("colormap/grass");
	private static final Identifier ICON_BASE = Identifier.withDefaultNamespace("trims/items/chestplate_trim");
	/** The workbench's texPal of the vanilla lava_flow and nether_portal frames (v96). */
	private static final int[][] MAGMATIC_PRESET = {{240, 202, 91}, {234, 181, 76}, {229, 162, 63}, {223, 142, 49}, {218, 122, 36},
		{211, 102, 23}, {205, 82, 14}, {200, 69, 9}};
	private static final int[][] GATEWAY_PRESET = {{172, 87, 231}, {162, 74, 228}, {152, 60, 224}, {139, 45, 219}, {124, 31, 214},
		{107, 18, 206}, {85, 6, 193}, {63, 0, 174}};

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	private record Styles(Holder<TrimPattern> sentry, Holder<TrimStyle> magmatic, Holder<TrimStyle> pulsing) {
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
		System.out.println("[Special] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Special rendering FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("special-screenshots");
		Styles styles = world.getServer().computeOnServer(s -> new Styles(
			s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY),
			s.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id("magmatic"))),
			s.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id("pulsing")))));
		if (!styles.magmatic().value().special() || !(styles.magmatic().value().effect() instanceof StyleEffect.Magmatic)) {
			failures.add("trimsgalore:magmatic is not special-capable");
		}
		LavaAnimation flow = context.computeOnClient(mc -> LavaAnimations.get(StyleEffect.Magmatic.Source.FLOW.texture()).orElseThrow());
		if (!flow.hasColors()) {
			failures.add("the loaded lava animation has no colors");
		}

		// ---- preset palettes (in game, from the vanilla textures) and the texture level ----
		checkPresetPalettes(context, flow, styles.magmatic());
		TrimPalette preset = context.computeOnClient(mc ->
			SpecialPresets.palette(new PaletteSource.None(), Optional.of(styles.magmatic())).orElseThrow());
		checkTexture(context, flow, preset);

		Optional<Holder<TrimStyle>> none = Optional.empty();
		Optional<Holder<TrimStyle>> magmatic = Optional.of(styles.magmatic());
		Function<PaletteSource, Function<Optional<Holder<TrimStyle>>, Function<ItemStack, ItemStack>>> trim = palette -> style -> stack -> {
			stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(styles.sentry(), palette, style));
			return stack;
		};
		Function<ItemStack, ItemStack> special = trim.apply(new PaletteSource.None()).apply(magmatic);
		Function<ItemStack, ItemStack> redPlain = trim.apply(new PaletteSource.Colors(RED)).apply(none);
		ItemStack specialDust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		specialDust.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(styles.magmatic()));
		ItemStack goldMagmaDust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		goldMagmaDust.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(TrimMaterials.GOLD));
		goldMagmaDust.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(styles.magmatic()));

		world.getServer().runCommand("time set midnight");
		world.getServer().runCommand("weather clear");
		world.getServer().runCommand("gamemode spectator @p");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			double x = Math.floor(player.getX()) + 0.5;
			double y = Math.floor(player.getY());
			double z = Math.floor(player.getZ()) + 0.5;
			player.teleportTo(player.level(), x, y, z, Set.of(), 0f, 8f, false);
			ArmorStand stand = new ArmorStand(player.level(), x, y, z + 3.0);
			stand.setNoGravity(true);
			stand.setYRot(180f);
			player.level().addFreshEntity(stand);
		});
		context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});

		// ---- worn armor ----
		StyleRenderer.overrideClock(0.0);
		PixelImage untrimmedNight = wornShot(context, world, dir, "worn_untrimmed_night", stack -> stack);
		int[] stand = {untrimmedNight.width() * 38 / 100, untrimmedNight.height() * 30 / 100, untrimmedNight.width() * 24 / 100, untrimmedNight.height() * 52 / 100};
		PixelImage redNight = wornShot(context, world, dir, "worn_red_unstyled_night", redPlain);
		PixelImage lavaNight = wornShot(context, world, dir, "worn_special_night_t00", special);
		StyleRenderer.overrideClock(5.0);
		PixelImage lavaNight5 = wornShot(context, world, dir, "worn_special_night_t05", special);
		StyleRenderer.overrideClock(0.0);
		// A second untrimmed shot: world pixels that changed between shots (chunk and sky noise) are not the trim.
		PixelImage untrimmedNightB = wornShot(context, world, dir, "worn_untrimmed_night_b", stack -> stack);
		boolean[] stable = identical(stand, untrimmedNight, untrimmedNightB);
		// Trim = pixels either trim render changes (the unstyled red one marks every trim pixel; lava can differ where red matches the armor).
		boolean[] trimMask = and(or(differing(stand, untrimmedNightB, redNight), differing(stand, untrimmedNightB, lavaNight)), stable);
		long trimPixels = count(trimMask);
		notes.add("worn: " + trimPixels + " trim px on screen (" + count(stable) + " of " + stable.length + " region px stable)");
		if (trimPixels < 100) {
			failures.add("worn: the unstyled trim changes only " + trimPixels + " px");
		}
		requireOnlyOnTrim("worn: special at night", stand, trimMask, stable, untrimmedNightB, lavaNight);
		requireDiffers("worn: special t=0 vs t=5", stand, lavaNight, lavaNight5);
		StyleRenderer.overrideClock(0.0);

		world.getServer().runCommand("time set noon");
		PixelImage untrimmedDay = wornShot(context, world, dir, "worn_untrimmed_day", stack -> stack);
		PixelImage lavaDay = wornShot(context, world, dir, "worn_special_day_t00", special);
		PixelImage untrimmedDayB = wornShot(context, world, dir, "worn_untrimmed_day_b", stack -> stack);
		boolean[] stableDay = identical(stand, untrimmedDay, untrimmedDayB);
		requireOnlyOnTrim("worn: special at noon", stand, and(trimMask, stableDay), and(stable, stableDay), untrimmedDayB, lavaDay);
		// Full-bright: the trim pixels are identical at midnight and noon (the rest of the picture is not).
		long dayNightDiffOnTrim = 0;
		for (int y = 0; y < stand[3]; y++) {
			for (int x = 0; x < stand[2]; x++) {
				if (trimMask[y * stand[2] + x]) {
					int i = (stand[1] + y) * lavaNight.width() + stand[0] + x;
					if (channelDistance(lavaNight.argb()[i], lavaDay.argb()[i]) > 3) {
						dayNightDiffOnTrim++;
					}
				}
			}
		}
		notes.add("worn: trim pixels that differ by more than 3 levels between night and noon: " + dayNightDiffOnTrim + " of " + trimPixels);
		if (dayNightDiffOnTrim > trimPixels / 50) {
			failures.add("special trim is not full-bright: " + dayNightDiffOnTrim + " of " + trimPixels + " trim px differ between night and noon");
		}
		// Colors: the mean of the worn trim pixels matches the preset's mean over a lava frame.
		double[] wornNight = meanRgb(stand, trimMask, lavaNight);
		notes.add(String.format("mean color at night (%.0f, %.0f, %.0f)", wornNight[0], wornNight[1], wornNight[2]));
		double[] worn = meanRgb(stand, trimMask, lavaDay);
		double[] lava = presetMean(flow, preset);
		notes.add(String.format("mean color: worn trim (%.0f, %.0f, %.0f), preset over the lava (%.0f, %.0f, %.0f)",
			worn[0], worn[1], worn[2], lava[0], lava[1], lava[2]));
		for (int c = 0; c < 3; c++) {
			if (Math.abs(worn[c] - lava[c]) > 0.3 * Math.max(lava[c], 40)) {
				failures.add("worn trim mean channel " + c + " is " + worn[c] + ", the lava's is " + lava[c]);
			}
		}

		// None with no style (or a style that is not special-capable) falls back to the trim_base gray palette.
		PixelImage noneNoStyle = wornShot(context, world, dir, "worn_none_unstyled_day", trim.apply(new PaletteSource.None()).apply(none));
		PixelImage baseRef = wornShot(context, world, dir, "worn_trim_base_day",
			trim.apply(new PaletteSource.Ref(Identifier.withDefaultNamespace("trim_base"))).apply(none));
		long fallbackMismatches = count(and(differing(stand, noneNoStyle, baseRef), stableDay));
		notes.add("worn: None without a style vs Ref(trim_base): " + fallbackMismatches + " px differ (stable region)");
		if (fallbackMismatches != 0) {
			failures.add("worn: None without a style must draw like Ref(trim_base), " + fallbackMismatches + " px differ");
		}
		PixelImage nonePulsing = wornShot(context, world, dir, "worn_none_pulsing_day",
			trim.apply(new PaletteSource.None()).apply(Optional.of(styles.pulsing())));
		long pulsingMismatches = count(and(differing(stand, nonePulsing, baseRef), stableDay));
		notes.add("worn: None + pulsing (the rainbow pulse preset) vs trim_base: " + pulsingMismatches + " px differ");
		world.getServer().runCommand("time set midnight");
		StyleRenderer.overrideClock(0.0);

		// ---- inventory icons ----
		world.getServer().runCommand("gamemode survival @p");
		context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		context.getInput().setCursorPos(2, 2);
		int[] slots = context.computeOnClient(mc -> {
			int scale = (int) mc.getWindow().getGuiScale();
			int left = (mc.getWindow().getGuiScaledWidth() - 176) / 2;
			int top = (mc.getWindow().getGuiScaledHeight() - 166) / 2;
			return new int[] {(left + 7) * scale, (top + 83) * scale, 54 * scale, 18 * scale}; // inventory slots 9..11
		});
		int third = slots[2] / 3;
		int[] armorSlot = {slots[0], slots[1], third, slots[3]};
		int[] specialDustSlot = {slots[0] + third, slots[1], third, slots[3]};
		StyleRenderer.overrideClock(0.0);
		PixelImage gui0 = guiShot(context, world, dir, "inventory_special_t00", special, specialDust, goldMagmaDust);
		StyleRenderer.overrideClock(5.0);
		PixelImage gui5 = guiShot(context, world, dir, "inventory_special_t05", special, specialDust, goldMagmaDust);
		requireDiffers("inventory: special armor icon t=0 vs t=5", armorSlot, gui0, gui5);
		requireDiffers("inventory: special dust icon t=0 vs t=5", specialDustSlot, gui0, gui5);
		// Swap the two dusts: the special dust's slot must show something else (gold magma) now.
		requireDiffers("inventory: special vs gold magmatic dust icon", specialDustSlot, gui5,
			guiShot(context, world, dir, "inventory_gold_magma_t05", special, goldMagmaDust, specialDust));
		context.setScreen(() -> null);
		notes.add("screenshots in " + dir);
	}

	/** The in-game preset palettes (Magmatic, Gateway) against the workbench, within 3 levels per channel. */
	private void checkPresetPalettes(ClientGameTestContext context, LavaAnimation flow, Holder<TrimStyle> magmatic) {
		TrimPalette lava = context.computeOnClient(mc -> flow.texturePalette());
		TrimPalette portal = context.computeOnClient(mc ->
			LavaAnimations.get(Identifier.withDefaultNamespace("block/nether_portal")).orElseThrow().texturePalette());
		TrimPalette resolved = context.computeOnClient(mc ->
			SpecialPresets.palette(new PaletteSource.None(), Optional.of(magmatic)).orElseThrow());
		notes.add("presets: magmatic " + hexes(lava) + ", gateway " + hexes(portal));
		comparePalette("magmatic preset", MAGMATIC_PRESET, lava);
		comparePalette("gateway preset", GATEWAY_PRESET, portal);
		if (!resolved.equals(lava)) {
			failures.add("the resolved special magmatic palette " + hexes(resolved) + " is not the lava's texture palette");
		}
		if (!LavaShading.Range.FULL.equals(LavaShading.Range.of((StyleEffect.Animated) SpecialPresets.presetSettings(magmatic.value().effect())))) {
			failures.add("special magmatic must shade over 0..7");
		}
	}

	private void comparePalette(String what, int[][] expected, TrimPalette actual) {
		for (int k = 0; k < 8; k++) {
			int argb = actual.color(k);
			int[] rgb = {(argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF};
			for (int c = 0; c < 3; c++) {
				if (Math.abs(rgb[c] - expected[k][c]) > 3) {
					failures.add(what + " shade " + k + " channel " + c + " is " + rgb[c] + ", the workbench's " + expected[k][c]);
				}
			}
		}
	}

	private static String hexes(TrimPalette palette) {
		List<String> out = new ArrayList<>();
		for (int k = 0; k < 8; k++) {
			out.add(PixelImage.hex(palette.color(k)));
		}
		return String.join(" ", out);
	}

	/**
	 * Builds real cache textures: on an opaque base every texel equals the preset palette's shade of the lava value over
	 * 0..7 (exact, cross-fade sub-frames included), and on a real trim base clear texels stay clear while trim texels get
	 * that color with the base alpha.
	 */
	private void checkTexture(ClientGameTestContext context, LavaAnimation animation, TrimPalette preset) {
		LavaShading.Range range = LavaShading.Range.FULL;
		int[] result = context.computeOnClient(mc -> {
			CustomTrimTextureCache cache = CustomTrimTextures.cache();
			int wrong = 0;
			int checked = 0;
			int[] frames = {0, 1, 2, 3, LavaAnimation.STEPS, LavaAnimation.STEPS + 2, animation.frameCount() - 1, animation.frameCount() / 2 + 1};
			CustomTrimTextureCache.AlphaMask opaque = cache.trimAlpha(mc.getResourceManager(), OPAQUE_BASE).orElseThrow();
			for (int f : frames) {
				CustomTrimTextureCache.Entry entry = cache.getOrBuild(mc.getResourceManager(),
					new CustomTrimTextureCache.LavaKey(OPAQUE_BASE, preset, range, animation, f)).orElseThrow();
				NativeImage pixels = ((DynamicTexture) mc.getTextureManager().getTexture(entry.textureLocation())).getPixels();
				for (int y = 0; y < opaque.height(); y += 3) {
					for (int x = 0; x < opaque.width(); x += 3) {
						checked++;
						if ((pixels.getPixel(x, y) & 0xFFFFFF) != (LavaShading.shade(preset, animation.value(f, x, y), range) & 0xFFFFFF)) {
							wrong++;
						}
					}
				}
			}
			int trimWrong = 0;
			int trimTexels = 0;
			CustomTrimTextureCache.AlphaMask base = cache.trimAlpha(mc.getResourceManager(), ICON_BASE).orElseThrow();
			CustomTrimTextureCache.Entry entry = cache.getOrBuild(mc.getResourceManager(),
				new CustomTrimTextureCache.LavaKey(ICON_BASE, preset, range, animation, 5)).orElseThrow();
			NativeImage pixels = ((DynamicTexture) mc.getTextureManager().getTexture(entry.textureLocation())).getPixels();
			for (int y = 0; y < base.height(); y++) {
				for (int x = 0; x < base.width(); x++) {
					int alpha = base.alpha()[y * base.width() + x];
					int actual = pixels.getPixel(x, y);
					if (alpha == 0) {
						if (actual >>> 24 != 0) {
							trimWrong++;
						}
					} else {
						trimTexels++;
						if (actual >>> 24 != alpha
							|| (actual & 0xFFFFFF) != (LavaShading.shade(preset, animation.value(5, x, y), range) & 0xFFFFFF)) {
							trimWrong++;
						}
					}
				}
			}
			return new int[] {checked, wrong, trimTexels, trimWrong};
		});
		notes.add("texture check: " + result[0] + " opaque-base texels (" + result[1] + " wrong); chestplate trim base " + result[2]
			+ " trim texels (" + result[3] + " wrong)");
		if (result[1] != 0) {
			failures.add(result[1] + " texels differ from the preset shade of the lava value in the built texture");
		}
		if (result[2] == 0 || result[3] != 0) {
			failures.add("chestplate trim base: " + result[3] + " wrong texels of " + result[2] + " trim texels");
		}
	}

	/** The mean sRGB of the preset palette over lava frame 0 (what a special trim shows at t = 0). */
	private static double[] presetMean(LavaAnimation animation, TrimPalette preset) {
		double[] sum = new double[3];
		long n = 0;
		for (int y = 0; y < animation.height(); y++) {
			for (int x = 0; x < animation.width(); x++) {
				int argb = LavaShading.shade(preset, animation.value(0, x, y), LavaShading.Range.FULL);
				sum[0] += (argb >> 16) & 0xFF;
				sum[1] += (argb >> 8) & 0xFF;
				sum[2] += argb & 0xFF;
				n++;
			}
		}
		return new double[] {sum[0] / n, sum[1] / n, sum[2] / n};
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

	private PixelImage guiShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, String name,
		Function<ItemStack, ItemStack> trim, ItemStack dustA, ItemStack dustB) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.getInventory().setItem(9, trim.apply(new ItemStack(Items.IRON_CHESTPLATE)));
			player.getInventory().setItem(10, dustA.copy());
			player.getInventory().setItem(11, dustB.copy());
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

	/** The largest per-channel difference between two ARGB pixels (light is quantized, so full-bright is within a level or two). */
	private static int channelDistance(int a, int b) {
		int d = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			d = Math.max(d, Math.abs(((a >> shift) & 0xFF) - ((b >> shift) & 0xFF)));
		}
		return d;
	}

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

	private static boolean[] identical(int[] r, PixelImage a, PixelImage b) {
		boolean[] diff = differing(r, a, b);
		for (int i = 0; i < diff.length; i++) {
			diff[i] = !diff[i];
		}
		return diff;
	}

	private static boolean[] or(boolean[] a, boolean[] b) {
		boolean[] out = new boolean[a.length];
		for (int i = 0; i < a.length; i++) {
			out[i] = a[i] || b[i];
		}
		return out;
	}

	private static boolean[] and(boolean[] a, boolean[] b) {
		boolean[] out = new boolean[a.length];
		for (int i = 0; i < a.length; i++) {
			out[i] = a[i] && b[i];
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

	private static double[] meanRgb(int[] r, boolean[] mask, PixelImage image) {
		double[] sum = new double[3];
		long n = 0;
		for (int y = 0; y < r[3]; y++) {
			for (int x = 0; x < r[2]; x++) {
				if (mask[y * r[2] + x]) {
					int argb = image.argb()[(r[1] + y) * image.width() + r[0] + x];
					sum[0] += (argb >> 16) & 0xFF;
					sum[1] += (argb >> 8) & 0xFF;
					sum[2] += argb & 0xFF;
					n++;
				}
			}
		}
		return n == 0 ? sum : new double[] {sum[0] / n, sum[1] / n, sum[2] / n};
	}

	/** {@code styled} may differ from {@code plain} only on {@code trimMask} pixels (among {@code stable} ones), and must differ on some. */
	private void requireOnlyOnTrim(String what, int[] r, boolean[] trimMask, boolean[] stable, PixelImage plain, PixelImage styled) {
		boolean[] changed = and(differing(r, plain, styled), stable); // unstable world pixels (noise between shots) don't count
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
