package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.client.journal.JournalScreen;
import io.github.mackle449.trimsgalore.client.render.IrisCompat;
import io.github.mackle449.trimsgalore.client.render.LavaAnimations;
import io.github.mackle449.trimsgalore.client.render.SpecialPresets;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingTrims;
import io.github.mackle449.trimsgalore.item.TrimmingJournalItem;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.LightBlock;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.station.TrimmingStationScreen;
import io.github.mackle449.trimsgalore.client.station.VanillaDesigns;
import io.github.mackle449.trimsgalore.client.tuner.DustTunerScreen;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.station.TrimmingStationMenu;
import io.github.mackle449.trimsgalore.station.TrimmingStations;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import io.github.mackle449.trimsgalore.trim.TunedDust;
import io.github.mackle449.trimsgalore.tuner.DustTuners;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Captures for the mod page gallery, run by {@code ./gradlew runClientGameTest -Pshaders} with the look of the real game
 * (Complementary Reimagined, player video settings, a dim room): the station and tuner screens, one close armor stand
 * per style (plain and special dust) over one loop of its animation, and each style's journal recipe page likewise.
 * The style clock is pinned to one tick per frame (50 ms, 20 fps) and the world advances one tick with it (Voided's
 * stars follow game time). Written to {@code build/run/clientGameTest/gallery}. Local only.
 */
public class GalleryClientGameTest implements FabricClientGameTest {
	private static final int WINDOW_W = 1920;
	private static final int WINDOW_H = 1080;
	private static final int STAND_W = 800;
	private static final int STAND_H = 1000;
	private static final int GUI_SCALE = 4;
	/** Narrow FOV, camera back: little perspective distortion. Visible height at the stand is 2.3 blocks. */
	private static final int FOV = 30;
	private static final double DISTANCE = 4.3;
	/** Loop for styles that never repeat (Twinkling, Voided) or are driven by sounds (Echoing): 4 s. */
	private static final int NO_PERIOD = 80;
	/** Mean luminance of the iron chest in the user's gallery image (trailer/gallery/hero.jpg). */
	private static final double REFERENCE_IRON = 121;

	private record Look(String style, ResourceKey<TrimMaterial> material) {
	}

	private static final List<Look> LOOKS = List.of(
		new Look("slime", TrimMaterials.EMERALD),
		new Look("pulsing", TrimMaterials.GOLD),
		new Look("twinkling", TrimMaterials.LAPIS),
		new Look("magmatic", TrimMaterials.REDSTONE),
		new Look("echoing", TrimMaterials.AMETHYST),
		new Look("gateway", TrimMaterials.DIAMOND),
		new Look("voided", TrimMaterials.DIAMOND));

	/** The next style-clock time; only moves forward. */
	private long clock = 1000;

	@Override
	public void runTest(ClientGameTestContext context) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("gallery");
		int fov = context.computeOnClient(mc -> mc.options.fov().get());
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			try {
				context.getInput().resizeWindow(WINDOW_W, WINDOW_H);
				context.runOnClient(mc -> {
					System.out.println("[Gallery] test options: " + options(mc));
					// The player's settings (run/options.txt of the real checkout).
					mc.options.graphicsPreset().set(GraphicsPreset.FANCY);
					mc.options.applyGraphicsPreset(GraphicsPreset.FANCY);
					mc.options.ambientOcclusion().set(true);
					mc.options.entityShadows().set(true);
					mc.options.gamma().set(0.5);
					mc.options.vignette().set(true);
					mc.options.cloudStatus().set(CloudStatus.FANCY);
					mc.options.renderDistance().set(16);
					// Sounds must play for Echoing to hear them; quiet.
					mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.1);
					System.out.println("[Gallery] used options: " + options(mc));
					mc.options.guiScale().set(GUI_SCALE);
					if (!mc.gui.hud.isHidden()) {
						mc.gui.hud.toggle();
					}
				});
				context.waitTicks(10);
				context.runOnClient(mc -> mc.resizeGui());
				ShaderGlowClientGameTest.installPack(context);
				context.runOnClient(mc -> ShaderGlowClientGameTest.setShaders(true));
				context.waitTicks(100);
				if (context.computeOnClient(mc -> IrisCompat.state()) != IrisCompat.State.PACK) {
					throw new AssertionError("the shader pack is not in use");
				}
				world.getServer().runCommand("time set noon");
				world.getServer().runCommand("weather clear");
				station(context, world, dir);
				tuner(context, world, dir);
				BlockPos room = room(context, world);
				stands(context, world, dir, room);
				trees(context, world, dir);
			} finally {
				StyleRenderer.overrideClock(null);
				context.runOnClient(mc -> {
					ShaderGlowClientGameTest.setShaders(false);
					mc.options.guiScale().set(0);
					mc.options.fov().set(fov);
				});
			}
		}
		System.out.println("[Gallery] screenshots in " + dir);
	}

	private static String options(Minecraft mc) {
		return "preset=" + mc.options.graphicsPreset().get() + " ao=" + mc.options.ambientOcclusion().get()
			+ " entityShadows=" + mc.options.entityShadows().get() + " gamma=" + mc.options.gamma().get()
			+ " vignette=" + mc.options.vignette().get() + " clouds=" + mc.options.cloudStatus().get()
			+ " renderDistance=" + mc.options.renderDistance().get();
	}

	private void station(ClientGameTestContext context, TestSingleplayerContext world, Path dir) {
		open(context, world, TrimmingStations.BLOCK.get().defaultBlockState(), 3);
		context.waitForScreen(TrimmingStationScreen.class);
		world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).containerMenu
			.getSlot(TrimmingStationMenu.INPUT_SLOT).set(new ItemStack(TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get())));
		context.waitTicks(5);
		context.clickScreenButton("Helmet");
		context.clickScreenButton("3D: Off");
		// Preview in a gold-and-white tuned dust, so the canvas and the stand show more than one hue.
		ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		dust.set(TrimsGaloreComponents.TUNED.get(), new TunedDust(TrimPalette.of(
			0xFFFFFFFF, 0xFFF4F4F4, 0xFFFFF0B0, 0xFFFFDC60, 0xFFF0C030, 0xFFD09818, 0xFFE8E8E8, 0xFF8A5A0C), Optional.empty()));
		context.runOnClient(mc -> {
			TrimmingStationScreen screen = (TrimmingStationScreen) mc.gui.screen();
			try {
				// The dust is picked from the journal tab in play; no test hook for it.
				Method choose = TrimmingStationScreen.class.getDeclaredMethod("chooseDust", ItemStack.class, Component.class, int.class);
				choose.setAccessible(true);
				choose.invoke(screen, dust, Component.literal("Gold"), 1);
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
			TrimPattern pattern = mc.level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SILENCE).value();
			screen.designEditor().load(VanillaDesigns.load(mc.getResourceManager(), pattern).orElseThrow(), Set.of(EquipmentSlot.HEAD));
		});
		screenShot(context, dir, "station");
		close(context);
	}

	private void tuner(ClientGameTestContext context, TestSingleplayerContext world, Path dir) {
		open(context, world, DustTuners.BLOCK.get().defaultBlockState(), 2);
		context.waitForScreen(DustTunerScreen.class);
		context.waitTicks(5);
		context.runOnClient(mc -> ((DustTunerScreen) mc.gui.screen()).tunerPalette().load(new int[] {
			0xFFFFD0E4, 0xFFFF9CC4, 0xFFF0689E, 0xFFC84478, 0xFFC4F0B0, 0xFF84D070, 0xFF4CA044, 0xFF2C6C2C}));
		context.clickScreenButton("3D: Off");
		context.runOnClient(mc -> wearSilence(mc, (DustTunerScreen) mc.gui.screen()));
		context.waitTicks(20);
		screenShot(context, dir, "tuner");
		close(context);
	}

	/** Places {@code block} ahead of the player and uses it, in survival with a near-empty inventory. */
	private void open(ClientGameTestContext context, TestSingleplayerContext world, net.minecraft.world.level.block.state.BlockState block, int ahead) {
		world.getServer().runCommand("gamemode survival @p");
		BlockPos pos = world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			BlockPos p = player.blockPosition().south(ahead);
			player.level().setBlock(p, block, 3);
			player.teleportTo(player.level(), p.getX() + 0.5, p.getY(), p.getZ() - 1.1, Set.of(), 0f, 30f, false);
			Knowledge.setLevel(player, 100);
			return p;
		});
		context.waitTicks(10);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.getInventory().clearContent();
			player.getInventory().setItem(0, new ItemStack(Items.IRON_HELMET));
			player.getInventory().setItem(1, new ItemStack(TrimsGaloreItems.TRIM_SHARDS.get(), 4));
			player.getInventory().setItem(9, new ItemStack(Items.GOLD_INGOT));
			player.getInventory().setItem(10, new ItemStack(Items.DIAMOND));
			BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
			player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
		});
	}

	private static void close(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(5);
	}

	/** A screen shot with the cursor parked in the corner (hovers nothing) and no toasts. */
	private static void screenShot(ClientGameTestContext context, Path dir, String name) {
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(30);
		context.runOnClient(mc -> mc.gui.toastManager().clear());
		shot(context, dir, name);
	}

	private static Path shot(ClientGameTestContext context, Path dir, String name) {
		return context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(dir));
	}

	/** Silence uses the most shades of any vanilla trim (user), so the preview shows the palette. */
	private static void wearSilence(Minecraft mc, DustTunerScreen screen) {
		try {
			// Picked through the pattern popup in play; no test hook for it.
			Field patterns = DustTunerScreen.class.getDeclaredField("patterns");
			Field index = DustTunerScreen.class.getDeclaredField("patternIndex");
			patterns.setAccessible(true);
			index.setAccessible(true);
			int silence = ((List<?>) patterns.get(screen)).indexOf(mc.level.registryAccess()
				.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SILENCE));
			if (silence < 0) {
				throw new AssertionError("the tuner has no Silence pattern");
			}
			index.setInt(screen, silence);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** A dim indoor room, open behind the camera to some daylight; returns the block the stand stands in. */
	private BlockPos room(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runCommand("gamemode spectator @p");
		world.getServer().runCommand("kill @e[type=!player]");
		BlockPos base = world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			BlockPos b = player.blockPosition().east(40);
			var level = player.level();
			for (int x = -5; x <= 5; x++) {
				for (int y = -1; y <= 5; y++) {
					for (int z = -8; z <= 2; z++) {
						boolean wall = Math.abs(x) == 5 || y == 5 || z == 2;
						// The alcove behind the stand: a frame of pillars and a lintel.
						boolean frame = z == 1 && (Math.abs(x) == 2 && y <= 2 || Math.abs(x) <= 2 && y == 3);
						level.setBlock(b.offset(x, y, z), (y == -1 ? Blocks.ROOTED_DIRT : frame ? Blocks.DEEPSLATE_TILES
							: z == 2 && Math.abs(x) <= 2 ? Blocks.DEEPSLATE_BRICKS : wall ? Blocks.STONE_BRICKS : Blocks.AIR)
							.defaultBlockState(), 2);
					}
				}
			}
			player.teleportTo(level, b.getX() + 0.5, b.getY() + 1.0 - 1.62, b.getZ() + 0.5 - DISTANCE, Set.of(), 0f, 0f, false);
			return b;
		});
		context.getInput().resizeWindow(STAND_W, STAND_H);
		context.runOnClient(mc -> mc.options.fov().set(FOV));
		context.waitTicks(10);
		context.runOnClient(mc -> mc.resizeGui());
		return base;
	}

	private static void lights(TestSingleplayerContext world, BlockPos base, int level) {
		world.getServer().runOnServer(server -> {
			var overworld = server.getPlayerList().getPlayers().get(0).level();
			for (BlockPos at : List.of(base.offset(-1, 1, -1), base.offset(1, 1, -1))) {
				overworld.setBlock(at, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, level), 3);
			}
		});
	}

	/** Picks the light level whose iron chest is closest to the reference screenshot's. */
	private void calibrate(ClientGameTestContext context, TestSingleplayerContext world, Path dir, BlockPos base) {
		spawn(world, base, null, false);
		int best = 0;
		double bestError = Double.MAX_VALUE;
		for (int level = 9; level <= 15; level++) {
			lights(world, base, level);
			context.waitTicks(100);
			Path file = shot(context, dir.resolveSibling("gallery-calibration"), "light_" + level);
			try (InputStream in = Files.newInputStream(file); NativeImage image = NativeImage.read(in)) {
				double sum = 0;
				int n = 0;
				for (int y = -15; y <= 15; y++) {
					for (int x = -15; x <= 15; x++) {
						int p = image.getPixel(image.getWidth() / 2 + x, image.getHeight() * 43 / 100 + y);
						sum += 0.21 * (p >> 16 & 0xFF) + 0.72 * (p >> 8 & 0xFF) + 0.07 * (p & 0xFF);
						n++;
					}
				}
				System.out.println("[Gallery] light " + level + ": iron luminance " + sum / n);
				if (Math.abs(sum / n - REFERENCE_IRON) < bestError) {
					bestError = Math.abs(sum / n - REFERENCE_IRON);
					best = level;
				}
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
		}
		System.out.println("[Gallery] light level used: " + best);
		lights(world, base, best);
	}

	private void stands(ClientGameTestContext context, TestSingleplayerContext world, Path dir, BlockPos base) {
		calibrate(context, world, dir, base);
		for (Look look : LOOKS) {
			for (boolean special : new boolean[] {false, true}) {
				int id = spawn(world, base, look, special);
				boolean echoing = "echoing".equals(look.style());
				Runnable[] sound = {null};
				if (echoing) {
					// A note block's sound from beside the camera, once a second (4 per loop).
					sound[0] = () -> world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).level()
						.playSound(null, base.getX() + 2.5, base.getY() + 1.0, base.getZ() - 1.5, SoundEvents.NOTE_BLOCK_HARP,
							SoundSource.RECORDS, 1f, 1f));
				}
				context.runOnClient(mc -> mc.gui.toastManager().clear());
				// Settle (textures, the pack's temporal filters; Echoing: reach a steady run of blooms).
				for (int i = 0; i < (echoing ? 200 : 40); i++) {
					if (echoing && i % 20 == 0) {
						sound[0].run();
					}
					step(context);
				}
				int frames = period(context, look.style(), special);
				frames(context, dir, look.style() + "_" + (special ? "special" : "plain"), frames, sound[0]);
				if (echoing) {
					int heard = context.computeOnClient(mc -> EchoingTrims.blooms().stored(id).size());
					System.out.println("[Gallery] echoing " + (special ? "special" : "plain") + ": " + heard + " blooms from sounds");
				}
			}
		}
	}

	private static int period(ClientGameTestContext context, String style, boolean special) {
		return switch (style) {
			case "slime" -> 60;
			case "pulsing" -> special ? SpecialPresets.SPECIAL_PULSING_TICKS : 40;
			case "magmatic" -> loop(context, "block/lava_flow");
			case "gateway" -> loop(context, "block/nether_portal");
			default -> NO_PERIOD;
		};
	}

	/** The loop of an animated vanilla texture, in ticks. */
	private static int loop(ClientGameTestContext context, String texture) {
		double ticks = context.computeOnClient(mc -> LavaAnimations.get(Identifier.withDefaultNamespace(texture)).orElseThrow().cycleTicks());
		return (int) Math.round(ticks);
	}

	/** One tick of both clocks: the pinned style clock and the world's game time. */
	private void step(ClientGameTestContext context) {
		StyleRenderer.overrideClock((double) clock++);
		context.waitTicks(1);
	}

	/**
	 * Shoots {@code count} frames, the style clock one tick further each. A screenshot itself runs a game tick (it waits
	 * for the GPU readback), so game time needs no extra wait; the steps it actually took are logged.
	 */
	private void frames(ClientGameTestContext context, Path dir, String name, int count, Runnable sound) {
		long last = 0;
		Map<Long, Integer> steps = new TreeMap<>();
		for (int i = 0; i < count; i++) {
			if (sound != null && i % 20 == 0) {
				sound.run();
			}
			StyleRenderer.overrideClock((double) clock++);
			long game = context.computeOnClient(mc -> mc.level.getGameTime());
			if (i > 0) {
				steps.merge(game - last, 1, Integer::sum);
			}
			last = game;
			shot(context, dir, String.format("%s_%03d", name, i));
			if (context.computeOnClient(mc -> mc.level.getGameTime()) == game) {
				context.waitTicks(1);
			}
		}
		System.out.println("[Gallery] " + name + ": " + count + " frames (" + count * 50 + " ms), style clock +1 per frame, game ticks per frame " + steps);
	}

	/** One full iron stand; {@code look} null = untrimmed. Returns its entity id. */
	private int spawn(TestSingleplayerContext world, BlockPos base, Look look, boolean special) {
		return world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(32)).forEach(ArmorStand::discard);
			Holder<TrimPattern> pattern = server.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SILENCE);
			EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
			Item[] iron = {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};
			ArmorStand stand = new ArmorStand(player.level(), base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
			stand.setNoGravity(true);
			stand.setYRot(180f);
			for (int s = 0; s < slots.length; s++) {
				ItemStack armor = new ItemStack(iron[s]);
				if (look != null) {
					Holder<TrimStyle> style = server.registryAccess().lookupOrThrow(TrimStyle.KEY)
						.getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(look.style())));
					PaletteSource palette = special ? new PaletteSource.None() : new PaletteSource.Blend(DustComposition.of(look.material()));
					armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern, palette, Optional.of(style)));
				}
				stand.setItemSlot(slots[s], armor);
			}
			player.level().addFreshEntity(stand);
			return stand.getId();
		});
	}

	/** Each style's journal recipe page (styled dust from a mortar), over one loop of the plain dust's animation. */
	private void trees(ClientGameTestContext context, TestSingleplayerContext world, Path dir) {
		context.getInput().resizeWindow(WINDOW_W, WINDOW_H);
		world.getServer().runCommand("gamemode survival @p");
		world.getServer().runOnServer(server -> Knowledge.setLevel(server.getPlayerList().getPlayers().get(0), 100));
		context.waitTicks(10);
		context.runOnClient(mc -> {
			mc.resizeGui();
			TrimmingJournalItem.clientOpener.run();
		});
		context.waitForScreen(JournalScreen.class);
		context.getInput().setCursorPos(2, 2);
		for (Look look : LOOKS) {
			if (!context.computeOnClient(mc -> ((JournalScreen) mc.gui.screen()).goEntry("styles", look.style()))) {
				throw new AssertionError("no journal entry for " + look.style());
			}
			context.runOnClient(mc -> mc.gui.toastManager().clear());
			for (int i = 0; i < 20; i++) {
				step(context);
			}
			frames(context, dir, "tree_" + look.style(), period(context, look.style(), false), null);
		}
	}
}
