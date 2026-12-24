package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.config.TrimsGaloreClientConfig;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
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
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/**
 * The "reduce trim effects" client option and pause-screen animation. Worn Twinkling and Voided armor: normal = animated
 * (two times differ), reduced = static and the same as the unstyled trim. The advancements screen (a singleplayer pause
 * screen) with our tab: styled dust icons animate (two times differ), and stop when reduced. Screenshots go to
 * {@code reduce-effects-screenshots/}. Local only, like the other client GameTests.
 */
public class ReduceEffectsClientGameTest implements FabricClientGameTest {
	private static final TrimPalette RED = TrimPalette.of(
		0xFFFFA0A0, 0xFFFF7070, 0xFFF04848, 0xFFD83030, 0xFFC02020, 0xFFA01414, 0xFF800C0C, 0xFF600808);

	private static final long SAME_TOLERANCE_PX = 50;

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(context, world);
		} finally {
			context.runOnClient(mc -> TrimsGaloreClientConfig.setReduceEffects(false));
		}
		String report = String.join("; ", notes);
		System.out.println("[ReduceEffects] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Reduce effects FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("reduce-effects-screenshots");
		Holder<TrimPattern> sentry = world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY));
		Optional<Holder<TrimStyle>> twinkling = Optional.of(style(world, "twinkling"));
		Optional<Holder<TrimStyle>> voided = Optional.of(style(world, "voided"));
		PaletteSource red = new PaletteSource.Colors(RED);
		Function<Optional<Holder<TrimStyle>>, Function<ItemStack, ItemStack>> trim = st -> stack -> {
			stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(sentry, red, st));
			return stack;
		};

		world.getServer().runCommand("time set noon");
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
		hud(context, false);

		// ---- worn, normal: animated ----
		PixelImage plain = wornShot(context, world, dir, "worn_red_unstyled", trim.apply(Optional.empty()));
		PixelImage twinkleA = wornShot(context, world, dir, "worn_twinkling_normal_t0", trim.apply(twinkling));
		context.waitTicks(23);
		PixelImage twinkleB = wornShot(context, world, dir, "worn_twinkling_normal_t1", trim.apply(twinkling));
		PixelImage voidA = wornShot(context, world, dir, "worn_voided_normal_t0", trim.apply(voided));
		requireDiffers("normal twinkling t0 vs t1", twinkleA, twinkleB);
		requireDiffers("normal voided vs unstyled", voidA, plain);

		// ---- worn, reduced: static, drawn as the plain colored trim ----
		context.runOnClient(mc -> TrimsGaloreClientConfig.setReduceEffects(true));
		// The unstyled reference is retaken now: daylight drifts over ~100 ticks and shifts every pixel slightly.
		PixelImage rPlain = wornShot(context, world, dir, "worn_red_unstyled_reduced", trim.apply(Optional.empty()));
		PixelImage rTwinkleA = wornShot(context, world, dir, "worn_twinkling_reduced_t0", trim.apply(twinkling));
		context.waitTicks(23);
		PixelImage rTwinkleB = wornShot(context, world, dir, "worn_twinkling_reduced_t1", trim.apply(twinkling));
		PixelImage rVoid = wornShot(context, world, dir, "worn_voided_reduced", trim.apply(voided));
		requireSame("reduced twinkling t0 vs t1", rTwinkleA, rTwinkleB);
		requireSame("reduced twinkling vs unstyled", rTwinkleA, rPlain);
		requireSame("reduced voided vs unstyled", rVoid, rPlain);
		context.runOnClient(mc -> TrimsGaloreClientConfig.setReduceEffects(false));

		// ---- advancements screen (pauses singleplayer): styled dust icons animate ----
		world.getServer().runCommand("advancement grant @p everything");
		// The written template icon glints (vanilla, real time); a still glint keeps the shots comparable.
		double glintSpeed = context.computeOnClient(mc -> mc.options.glintSpeed().get());
		context.runOnClient(mc -> mc.options.glintSpeed().set(0.0));
		context.waitTicks(10);
		context.setScreen(() -> new AdvancementsScreen(Minecraft.getInstance().player.connection.getAdvancements()));
		context.runOnClient(mc -> {
			AdvancementHolder root = mc.player.connection.getAdvancements().get(TrimsGalore.id("root"));
			if (root == null) {
				failures.add("client has no trimsgalore:root advancement");
			} else {
				mc.player.connection.getAdvancements().setSelectedTab(root, true);
			}
		});
		context.waitTicks(5);
		notes.add("advancements screen paused the game: " + context.computeOnClient(Minecraft::isPaused));
		PixelImage advA = screenShot(context, dir, "advancements_normal_t0");
		context.waitTicks(23);
		PixelImage advB = screenShot(context, dir, "advancements_normal_t1");
		requireDiffers("advancements normal t0 vs t1", advA, advB);
		context.runOnClient(mc -> TrimsGaloreClientConfig.setReduceEffects(true));
		PixelImage rAdvA = screenShot(context, dir, "advancements_reduced_t0");
		context.waitTicks(23);
		PixelImage rAdvB = screenShot(context, dir, "advancements_reduced_t1");
		requireSame("advancements reduced t0 vs t1", rAdvA, rAdvB);
		context.runOnClient(mc -> TrimsGaloreClientConfig.setReduceEffects(false));
		context.setScreen(() -> null);

		voidedIconVsSlot(context, world, dir);
		context.runOnClient(mc -> mc.options.glintSpeed().set(glintSpeed));
	}

	/** The hotbar slot the dust goes in (not the selected one, whose frame would overlap). */
	private static final int SLOT = 4;

	/**
	 * The special Voided dust icon (set_voided) on the advancements screen at a large GUI scale, where vanilla's item atlas
	 * outgrows 512 px, next to the same dust in a hotbar slot: the advancement icon animates while paused, and the shots
	 * plus a side-by-side crop ({@code voided_icon_adv_t0_adv_t1_slot.png}) show grain and colors. Mean colors of the
	 * animated (Voided) pixels go to the notes.
	 */
	private void voidedIconVsSlot(ClientGameTestContext context, TestSingleplayerContext world, Path dir) {
		int[] window = context.computeOnClient(mc -> new int[] {mc.getWindow().getWidth(), mc.getWindow().getHeight()});
		int guiScale = context.computeOnClient(mc -> mc.options.guiScale().get());
		context.getInput().resizeWindow(2560, 1440);
		context.waitTicks(2);
		context.runOnClient(mc -> mc.options.guiScale().set(6));
		context.waitTicks(2);
		int scale = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
		notes.add("large GUI: window " + context.computeOnClient(mc -> mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight())
			+ " scale " + scale);
		int size = 16 * scale;
		context.getInput().setCursorPos(1, 1); // no hovered widget: hovering darkens the rest of the tab (vanilla fade)

		context.setScreen(() -> new AdvancementsScreen(Minecraft.getInstance().player.connection.getAdvancements()));
		context.runOnClient(mc -> mc.player.connection.getAdvancements().setSelectedTab(
			mc.player.connection.getAdvancements().get(TrimsGalore.id("root")), true));
		context.waitTicks(5);
		context.computeOnClient(ReduceEffectsClientGameTest::setVoidedIcon);
		context.waitTicks(2);
		int[] at = context.computeOnClient(ReduceEffectsClientGameTest::setVoidedIcon);
		notes.add("set_voided icon at GUI " + at[0] + "," + at[1] + "; item atlas "
			+ context.computeOnClient(ReduceEffectsClientGameTest::atlasSize) + " px");
		PixelImage advA = screenShot(context, dir, "voided_adv_large_t0");
		context.waitTicks(23);
		PixelImage advB = screenShot(context, dir, "voided_adv_large_t1");
		notes.add("atlas after shots " + context.computeOnClient(ReduceEffectsClientGameTest::atlasSize) + " px");
		context.setScreen(() -> null);

		Holder<TrimStyle> voided = style(world, "voided");
		world.getServer().runCommand("gamemode creative @p");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
			dust.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(voided));
			player.getInventory().setItem(SLOT, dust);
			player.getInventory().setSelectedSlot(0);
		});
		hud(context, true);
		context.waitTicks(10);
		PixelImage slotA = screenShot(context, dir, "voided_slot_large_t0");
		context.waitTicks(23);
		PixelImage slotB = screenShot(context, dir, "voided_slot_large_t1");
		int[] slot = context.computeOnClient(mc -> new int[] {
			mc.getWindow().getGuiScaledWidth() / 2 - 88 + 20 * SLOT, mc.getWindow().getGuiScaledHeight() - 19});

		int ax = at[0] * scale, ay = at[1] * scale, sx = slot[0] * scale, sy = slot[1] * scale;
		long advMoved = PixelImage.compareRegion(advA, ax, ay, advB, ax, ay, size, size).mismatches();
		notes.add("adv Voided icon t0 vs t1 (paused): " + advMoved + " px differ");
		if (advMoved == 0) {
			failures.add("advancements Voided icon frozen while paused");
		}
		notes.add("mean Voided color adv " + meanMoving(advA, advB, ax, ay, size) + " vs slot " + meanMoving(slotA, slotB, sx, sy, size));
		saveCrops(dir.resolve("voided_icon_adv_t0_adv_t1_slot.png"), size,
			new PixelImage[] {advA, advB, slotA}, new int[][] {{ax, ay}, {ax, ay}, {sx, sy}});

		world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).getInventory().setItem(SLOT, ItemStack.EMPTY));
		world.getServer().runCommand("gamemode spectator @p");
		hud(context, false);
		context.runOnClient(mc -> mc.options.guiScale().set(guiScale));
		context.getInput().resizeWindow(window[0], window[1]);
		context.waitTicks(2);
	}

	/** The GUI position of set_voided's icon in the open advancements screen's selected tab, scrolled into view. */
	private static int[] setVoidedIcon(Minecraft mc) {
		try {
			AdvancementsScreen screen = (AdvancementsScreen) mc.gui.screen();
			AdvancementTab tab = (AdvancementTab) field(AdvancementsScreen.class, "selectedTab").get(screen);
			AdvancementWidget widget = tab.getWidget(mc.player.connection.getAdvancements().get(TrimsGalore.id("set_voided")));
			Field scrollX = field(AdvancementTab.class, "scrollX");
			Field scrollY = field(AdvancementTab.class, "scrollY");
			// Center the widget's icon in the 234 x 113 tab area (scroll clamps).
			tab.scroll(117 - (scrollX.getDouble(tab) + widget.getX() + 16), 56 - (scrollY.getDouble(tab) + widget.getY() + 13));
			int left = field(AdvancementsScreen.class, "leftPos").getInt(screen);
			int top = field(AdvancementsScreen.class, "topPos").getInt(screen);
			return new int[] {
				left + 9 + Mth.floor(scrollX.getDouble(tab)) + widget.getX() + 8,
				top + 18 + Mth.floor(scrollY.getDouble(tab)) + widget.getY() + 5};
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
		Field f = owner.getDeclaredField(name);
		f.setAccessible(true);
		return f;
	}

	/** Vanilla's GUI item atlas size (px; 0 before one exists), or -1 if it can't be read. */
	private static int atlasSize(Minecraft mc) {
		try {
			for (Field f : mc.gameRenderer.getClass().getDeclaredFields()) {
				if (f.getType() == GuiRenderer.class) {
					f.setAccessible(true);
					Object atlas = field(GuiRenderer.class, "itemAtlas").get(f.get(mc.gameRenderer));
					return atlas == null ? 0 : ((GuiItemAtlas) atlas).textureSize();
				}
			}
		} catch (ReflectiveOperationException e) {
			return -1;
		}
		return -1;
	}

	/** Mean color (hex RGB) of the pixels that changed between two shots in a square region: the Voided texels. */
	private static String meanMoving(PixelImage a, PixelImage b, int x0, int y0, int size) {
		long r = 0, g = 0, bl = 0, n = 0;
		for (int y = y0; y < y0 + size; y++) {
			for (int x = x0; x < x0 + size; x++) {
				int p = a.get(x, y);
				if (p != b.get(x, y)) {
					r += (p >> 16) & 0xFF;
					g += (p >> 8) & 0xFF;
					bl += p & 0xFF;
					n++;
				}
			}
		}
		return n == 0 ? "none" : String.format("#%02X%02X%02X over %d px", r / n, g / n, bl / n, n);
	}

	/** Square crops of {@code shots} side by side (8 px magenta gaps) into one PNG for review. */
	private static void saveCrops(Path file, int size, PixelImage[] shots, int[][] at) {
		int gap = 8;
		try (NativeImage out = new NativeImage(shots.length * (size + gap) - gap, size, true)) {
			out.fillRect(0, 0, out.getWidth(), size, 0xFFFF00FF);
			for (int i = 0; i < shots.length; i++) {
				for (int y = 0; y < size; y++) {
					for (int x = 0; x < size; x++) {
						out.setPixel(i * (size + gap) + x, y, shots[i].get(at[i][0] + x, at[i][1] + y));
					}
				}
			}
			out.writeToFile(file);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot write " + file, e);
		}
	}

	private static Holder<TrimStyle> style(TestSingleplayerContext world, String id) {
		return world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(id))));
	}

	private static void hud(ClientGameTestContext context, boolean shown) {
		context.runOnClient(mc -> {
			if (mc.gui.hud.isHidden() == shown) {
				mc.gui.hud.toggle();
			}
		});
	}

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

	/** A screen shot with no toasts (the grant queues many; they would differ between shots). */
	private static PixelImage screenShot(ClientGameTestContext context, Path dir, String name) {
		context.runOnClient(mc -> mc.gui.toastManager().clear());
		context.waitTicks(1);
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

	private long mismatches(PixelImage a, PixelImage b) {
		return PixelImage.compareRegion(a, 0, 0, b, 0, 0, a.width(), a.height()).mismatches();
	}

	private void requireDiffers(String what, PixelImage a, PixelImage b) {
		long n = mismatches(a, b);
		notes.add(what + ": " + n + " px differ");
		if (n == 0) {
			failures.add(what + ": must differ");
		}
	}

	/** Identical up to {@link #SAME_TOLERANCE_PX} (stray non-trim noise; an animated trim changes far more). */
	private void requireSame(String what, PixelImage a, PixelImage b) {
		long n = mismatches(a, b);
		notes.add(what + ": " + n + " px differ");
		if (n > SAME_TOLERANCE_PX) {
			failures.add(what + ": must be identical");
		}
	}
}
