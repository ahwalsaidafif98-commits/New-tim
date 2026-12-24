package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.LavaAnimations;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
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
 * Phase 3 step 3b acceptance: the magmatic style, a trim recolored per frame from vanilla lava and drawn
 * full-bright (a vivid red {@code Colors} trim on iron so trim pixels stand out).
 *
 * <ul>
 *   <li>Worn (armor stand): shots at different times differ; against the unstyled trim only trim pixels change;
 *       the trim is as bright at midnight as at noon (full-bright) while the unstyled trim is darker at night.</li>
 *   <li>A trim texture frame (opaque base, so every texel is trim): a texel whose lava value is exactly 1 equals the
 *       palette shade 0 (no hot color), and every texel equals {@link LavaShading#shade}.</li>
 *   <li>Item frame (the FIXED item path held and dropped items share) and inventory icons: magmatic chestplate and
 *       dust differ between times (the GUI cache must redraw them); {@code lava_still} works too.</li>
 *   <li>Cache: bytes for a full loop of worn textures, chestplate icons and dust icons are reported.</li>
 * </ul>
 * Screenshots go to {@code magmatic-screenshots/}. Local only, like the other client GameTests.
 */
public class MagmaticClientGameTest implements FabricClientGameTest {
	private static final TrimPalette RED = TrimPalette.of(
		0xFFFFA0A0, 0xFFFF7070, 0xFFF04848, 0xFFD83030, 0xFFC02020, 0xFFA01414, 0xFF800C0C, 0xFF600808);
	private static final DustComposition GOLD = DustComposition.of(TrimMaterials.GOLD);
	/** A large, fully opaque vanilla texture (read at runtime, never copied): every texel is "trim". */
	private static final Identifier OPAQUE_BASE = Identifier.withDefaultNamespace("colormap/grass");

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	private record Styles(Holder<TrimPattern> sentry, Holder<TrimStyle> magmatic, Holder<TrimStyle> still) {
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
		System.out.println("[Magmatic] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Magmatic rendering FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("magmatic-screenshots");
		Styles styles = world.getServer().computeOnServer(s -> new Styles(
			s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY),
			s.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id("magmatic"))),
			s.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id("gametest_lava_still")))));
		if (!(styles.magmatic().value().effect() instanceof StyleEffect.Magmatic flow) || !flow.equals(new StyleEffect.Magmatic())) {
			failures.add("trimsgalore:magmatic is not the default lava_flow style: " + styles.magmatic().value().effect());
		}
		if (!(styles.still().value().effect() instanceof StyleEffect.Magmatic still) || still.source() != StyleEffect.Magmatic.Source.STILL) {
			failures.add("trimsgalore:gametest_lava_still is not a lava_still style: " + styles.still().value().effect());
		}
		LavaAnimation flowAnimation = context.computeOnClient(mc -> LavaAnimations.get(StyleEffect.Magmatic.Source.FLOW.texture()).orElseThrow());
		LavaAnimation stillAnimation = context.computeOnClient(mc -> LavaAnimations.get(StyleEffect.Magmatic.Source.STILL.texture()).orElseThrow());
		notes.add("lava_flow " + flowAnimation.width() + "x" + flowAnimation.height() + ", " + flowAnimation.frameCount() + " frames, "
			+ flowAnimation.cycleTicks() + " ticks; lava_still " + stillAnimation.width() + "x" + stillAnimation.height() + ", "
			+ stillAnimation.frameCount() + " frames, " + stillAnimation.cycleTicks() + " ticks");
		Optional<Holder<TrimStyle>> none = Optional.empty();
		Optional<Holder<TrimStyle>> magmatic = Optional.of(styles.magmatic());
		Optional<Holder<TrimStyle>> lavaStill = Optional.of(styles.still());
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

		// ---- one lava frame as a texture: v = 1 texels are palette shade 0 ----
		checkLavaTexture(context, flowAnimation, "lava_flow");
		checkLavaTexture(context, stillAnimation, "lava_still");

		// Dark scene: midnight, clear, spectator, an armor stand 3 blocks ahead.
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

		// ---- worn armor, night ----
		StyleRenderer.overrideClock(0.0);
		PixelImage untrimmed = wornShot(context, world, dir, "worn_untrimmed_night", stack -> stack);
		int[] stand = {untrimmed.width() * 38 / 100, untrimmed.height() * 30 / 100, untrimmed.width() * 24 / 100, untrimmed.height() * 52 / 100};
		PixelImage plainNight = wornShot(context, world, dir, "worn_red_unstyled_night", trim.apply(none));
		boolean[] trimMask = differing(stand, untrimmed, plainNight);
		long trimPixels = count(trimMask);
		notes.add("worn: " + trimPixels + " trim px on screen");
		if (trimPixels < 100) {
			failures.add("worn: the unstyled trim changes only " + trimPixels + " px");
		}
		List<PixelImage> sequence = new ArrayList<>();
		for (int t : new int[] {0, 2, 5, 9}) {
			StyleRenderer.overrideClock((double) t);
			PixelImage shot = wornShot(context, world, dir, "worn_red_magmatic_night_t" + String.format("%02d", t), trim.apply(magmatic));
			sequence.add(shot);
			requireOnlyOnTrim("worn: magmatic t=" + t, stand, trimMask, plainNight, shot);
		}
		requireDiffers("worn: magmatic t=0 vs t=2", stand, sequence.get(0), sequence.get(1));
		requireDiffers("worn: magmatic t=2 vs t=5", stand, sequence.get(1), sequence.get(2));
		requireDiffers("worn: magmatic t=5 vs t=9", stand, sequence.get(2), sequence.get(3));
		StyleRenderer.overrideClock(flowAnimation.cycleTicks());
		requireIdentical("worn: magmatic t=0 vs one loop later", stand, sequence.get(0),
			wornShot(context, world, dir, "worn_red_magmatic_night_loop", trim.apply(magmatic)));
		StyleRenderer.overrideClock(0.0);
		requireDiffers("worn: lava_still vs lava_flow at t=0", stand, sequence.get(0),
			wornShot(context, world, dir, "worn_red_lava_still_night_t00", trim.apply(lavaStill)));
		StyleRenderer.overrideClock(0.0);
		requireDiffers("worn: magmatic vs unstyled trim", stand, plainNight, sequence.get(0));

		// ---- full-bright: trim pixels as bright at midnight as at noon; the unstyled trim is not ----
		world.getServer().runCommand("time set noon");
		PixelImage untrimmedDay = wornShot(context, world, dir, "worn_untrimmed_day", stack -> stack);
		PixelImage plainDay = wornShot(context, world, dir, "worn_red_unstyled_day", trim.apply(none));
		PixelImage lavaDay = wornShot(context, world, dir, "worn_red_magmatic_day_t00", trim.apply(magmatic));
		// The lava's own pixels (what magmatic changes vs the plain red trim): trimMask also holds world pixels that
		// moved between the untrimmed and trimmed shots (chunk and sky noise), which would skew a night/noon comparison.
		boolean[] lavaPixels = differing(stand, plainNight, sequence.get(0));
		double lavaNight = meanLuminance(stand, lavaPixels, sequence.get(0));
		double lavaNoon = meanLuminance(stand, lavaPixels, lavaDay);
		double plainNightLuma = meanLuminance(stand, trimMask, plainNight);
		double plainNoonLuma = meanLuminance(stand, trimMask, plainDay);
		notes.add(String.format("trim luminance: magmatic night %.1f / noon %.1f, unstyled night %.1f / noon %.1f",
			lavaNight, lavaNoon, plainNightLuma, plainNoonLuma));
		if (plainNoonLuma < plainNightLuma * 1.2) {
			failures.add("sanity: the unstyled trim should be much brighter at noon than at midnight");
		}
		if (Math.abs(lavaNight - lavaNoon) > 0.03 * lavaNoon) {
			failures.add("magmatic trim is not full-bright: night " + lavaNight + " vs noon " + lavaNoon);
		}
		requireOnlyOnTrim("worn: magmatic at noon", stand, differing(stand, untrimmedDay, plainDay), plainDay, lavaDay);
		world.getServer().runCommand("time set midnight");
		StyleRenderer.overrideClock(0.0);

		// ---- in the world: item frame (the FIXED item path held and dropped items share) ----
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)).forEach(ArmorStand::discard);
			player.level().setBlockAndUpdate(origin.offset(0, 1, 3), Blocks.STONE.defaultBlockState());
			player.level().addFreshEntity(new ItemFrame(player.level(), origin.offset(0, 1, 2), Direction.NORTH));
		});
		int[] center = {untrimmed.width() * 35 / 100, untrimmed.height() * 20 / 100, untrimmed.width() * 30 / 100, untrimmed.height() * 60 / 100};
		Function<ItemStack, ItemStack> chest = trim.apply(magmatic);
		PixelImage frameArmor0 = frameShot(context, world, dir, "frame_chestplate_magmatic_t00", chest.apply(new ItemStack(Items.IRON_CHESTPLATE)));
		PixelImage frameDust0 = frameShot(context, world, dir, "frame_dust_magmatic_t00", dust.apply(magmatic));
		PixelImage frameArmorPlain = frameShot(context, world, dir, "frame_chestplate_unstyled", trim.apply(none).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		StyleRenderer.overrideClock(5.0);
		PixelImage frameArmor5 = frameShot(context, world, dir, "frame_chestplate_magmatic_t05", chest.apply(new ItemStack(Items.IRON_CHESTPLATE)));
		PixelImage frameDust5 = frameShot(context, world, dir, "frame_dust_magmatic_t05", dust.apply(magmatic));
		requireDiffers("item frame: magmatic chestplate t=0 vs t=5", center, frameArmor0, frameArmor5);
		requireDiffers("item frame: magmatic dust t=0 vs t=5", center, frameDust0, frameDust5);
		requireDiffers("item frame: magmatic vs unstyled chestplate", center, frameArmor0, frameArmorPlain);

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
		PixelImage gui0 = guiShot(context, world, dir, "inventory_magmatic_t00", trim.apply(magmatic), dust.apply(magmatic));
		StyleRenderer.overrideClock(5.0);
		PixelImage gui5 = guiShot(context, world, dir, "inventory_magmatic_t05", trim.apply(magmatic), dust.apply(magmatic));
		requireDiffers("inventory: magmatic chestplate icon t=0 vs t=5", armorSlot, gui0, gui5);
		requireDiffers("inventory: magmatic dust icon t=0 vs t=5", dustSlot, gui0, gui5);
		PixelImage guiPlain = guiShot(context, world, dir, "inventory_unstyled", trim.apply(none), dust.apply(none));
		requireDiffers("inventory: magmatic vs unstyled icons", slots, gui5, guiPlain);
		context.setScreen(() -> null);

		// ---- cache: bytes for a full loop of each kind (clock stepped one mask frame per tick) ----
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.getInventory().clearContent();
			ArmorStand armorStand = new ArmorStand(player.level(), origin.getX() + 0.5, origin.getY(), origin.getZ() + 3.5);
			armorStand.setNoGravity(true);
			armorStand.setItemSlot(EquipmentSlot.CHEST, chest.apply(new ItemStack(Items.IRON_CHESTPLATE)));
			armorStand.setItemSlot(EquipmentSlot.LEGS, chest.apply(new ItemStack(Items.IRON_LEGGINGS)));
			player.level().addFreshEntity(armorStand);
		});
		context.runOnClient(mc -> CustomTrimTextures.cache().clear());
		context.waitTicks(5);
		long wornBytes = loop(context, flowAnimation);
		notes.add("cache: worn chestplate + leggings, one lava_flow loop (" + flowAnimation.frameCount() + " frames): " + wornBytes + " B");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)).forEach(ArmorStand::discard);
		});
		context.runOnClient(mc -> CustomTrimTextures.cache().clear());
		frameShot(context, world, dir, "frame_chestplate_magmatic_loop", chest.apply(new ItemStack(Items.IRON_CHESTPLATE)));
		long iconBytes = loop(context, flowAnimation);
		notes.add("cache: chestplate icon, one loop: " + iconBytes + " B");
		context.runOnClient(mc -> CustomTrimTextures.cache().clear());
		frameShot(context, world, dir, "frame_dust_magmatic_loop", dust.apply(magmatic));
		long dustBytes = loop(context, flowAnimation);
		notes.add("cache: dust icon, one loop: " + dustBytes + " B");
		notes.add("cache budget " + context.computeOnClient(mc -> CustomTrimTextures.cache().maxBytes()) + " B");
		notes.add("screenshots in " + dir);
	}

	/** Steps the clock one mask frame per tick through a whole loop (twice) and returns the cache bytes after. */
	private long loop(ClientGameTestContext context, LavaAnimation animation) {
		double perFrame = animation.cycleTicks() / animation.frameCount();
		for (int i = 0; i < animation.frameCount() * 2; i++) {
			StyleRenderer.overrideClock(i * perFrame + perFrame / 2);
			context.waitTick();
		}
		return context.computeOnClient(mc -> CustomTrimTextures.cache().bytes());
	}

	/**
	 * Builds the real cache texture of an opaque base at a source-frame boundary and checks every texel against
	 * {@link LavaShading}: a texel at v = 1 is exactly palette shade 0.
	 */
	private void checkLavaTexture(ClientGameTestContext context, LavaAnimation animation, String name) {
		int frame = 0;
		int hotTexels = 0;
		int[] result = context.computeOnClient(mc -> {
			CustomTrimTextureCache cache = CustomTrimTextures.cache();
			CustomTrimTextureCache.AlphaMask base = cache.trimAlpha(mc.getResourceManager(), OPAQUE_BASE).orElseThrow();
			int top = LavaShading.shade(RED, 1f, LavaShading.Range.MAGMATIC);
			// A source-frame boundary holding the brightest texel (v = 1 exactly).
			for (int f = 0; f < animation.frameCount(); f += LavaAnimation.STEPS) {
				boolean found = false;
				for (int y = 0; y < animation.height() && !found; y++) {
					for (int x = 0; x < animation.width() && !found; x++) {
						found = animation.value(f, x, y) >= 1f;
					}
				}
				if (!found) {
					continue;
				}
				CustomTrimTextureCache.Entry entry = cache.getOrBuild(mc.getResourceManager(),
					new CustomTrimTextureCache.LavaKey(OPAQUE_BASE, RED, LavaShading.Range.MAGMATIC, animation, f)).orElseThrow();
				AbstractTexture texture = mc.getTextureManager().getTexture(entry.textureLocation());
				NativeImage pixels = ((DynamicTexture) texture).getPixels();
				int hotCount = 0;
				int wrong = 0;
				for (int y = 0; y < base.height(); y++) {
					for (int x = 0; x < base.width(); x++) {
						float v = animation.value(f, x, y);
						int expected = LavaShading.shade(RED, v, LavaShading.Range.MAGMATIC) & 0xFFFFFF;
						int actual = pixels.getPixel(x, y);
						if ((actual & 0xFFFFFF) != expected || actual >>> 24 != 0xFF) {
							wrong++;
						}
						if (v >= 1f) {
							hotCount++;
							if ((actual & 0xFFFFFF) != (top & 0xFFFFFF)) {
								wrong++;
							}
						}
					}
				}
				return new int[] {f, hotCount, wrong, base.width(), base.height()};
			}
			return new int[] {-1, 0, 0, base.width(), base.height()};
		});
		frame = result[0];
		hotTexels = result[1];
		notes.add(name + " texture check: frame " + frame + ", " + hotTexels + " texels at v=1 on a " + result[3] + "x" + result[4]
			+ " base, " + result[2] + " wrong");
		if (frame < 0 || hotTexels == 0) {
			failures.add(name + ": no v=1 texel found to check shade 0");
		}
		if (result[2] != 0) {
			failures.add(name + ": " + result[2] + " texels differ from LavaShading in the built texture");
		}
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
