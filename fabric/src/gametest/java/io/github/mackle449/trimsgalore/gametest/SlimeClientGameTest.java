package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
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
 * Slime ({@code trimsgalore:slime}, scrolling body gradient) and special rainbow Pulsing: worn slime, colored and
 * special, differs between two times, the helmet and the boots show different shades at the same moment, an item
 * frame shows it on armor and dust; special pulsing shows two hues 40 ticks apart. Screenshots go to
 * {@code slime-screenshots/}. Local only, like the other client GameTests.
 */
public class SlimeClientGameTest implements FabricClientGameTest {
	private static final TrimPalette GREEN = TrimPalette.of(
		0xFFD8FFB0, 0xFFB0F070, 0xFF84DC48, 0xFF5CC030, 0xFF3FA020, 0xFF2A7C16, 0xFF1C5A0E, 0xFF103808);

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
		System.out.println("[Slime] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Slime rendering FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("slime-screenshots");
		Holder<TrimPattern> sentry = world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY));
		Function<String, Holder<TrimStyle>> styleOf = name -> world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(name))));
		Holder<TrimStyle> slime = styleOf.apply("slime");
		Holder<TrimStyle> pulsing = styleOf.apply("pulsing");
		if (!(slime.value().effect() instanceof StyleEffect.Slime) || !slime.value().special()) {
			failures.add("trimsgalore:slime is not a special slime style: " + slime.value());
		}
		if (!(pulsing.value().effect() instanceof StyleEffect.Pulsing) || !pulsing.value().special()) {
			failures.add("trimsgalore:pulsing is not a special pulsing style: " + pulsing.value());
		}
		Optional<Holder<TrimStyle>> none = Optional.empty();
		Function<PaletteSource, Function<Optional<Holder<TrimStyle>>, Function<ItemStack, ItemStack>>> trim = palette -> st -> stack -> {
			stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(sentry, palette, st));
			return stack;
		};
		PaletteSource colored = new PaletteSource.Colors(GREEN);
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

		// ---- worn: slime, colored and special (a full set, so helmet and boots are both there) ----
		StyleRenderer.overrideClock(10.0);
		PixelImage untrimmed = wornShot(context, world, dir, "worn_untrimmed_night", stack -> stack);
		int[] stand = {untrimmed.width() * 38 / 100, untrimmed.height() * 20 / 100, untrimmed.width() * 24 / 100, untrimmed.height() * 62 / 100};
		PixelImage plain = wornShot(context, world, dir, "worn_green_unstyled_night", trim.apply(colored).apply(none));
		boolean[] trimMask = differing(stand, untrimmed, plain);
		if (count(trimMask) < 100) {
			failures.add("worn: the unstyled trim changes only " + count(trimMask) + " px");
		}
		PixelImage green10 = wornShot(context, world, dir, "worn_green_slime_night_t10", trim.apply(colored).apply(Optional.of(slime)));
		StyleRenderer.overrideClock(50.0);
		PixelImage green50 = wornShot(context, world, dir, "worn_green_slime_night_t50", trim.apply(colored).apply(Optional.of(slime)));
		requireOnlyOnTrim("worn: colored slime t=10", stand, trimMask, plain, green10);
		requireOnlyOnTrim("worn: colored slime t=50", stand, trimMask, plain, green50);
		requireDiffers("worn: colored slime t=10 vs t=50", stand, green10, green50);

		StyleRenderer.overrideClock(10.0);
		PixelImage rainbow10 = wornShot(context, world, dir, "worn_special_slime_night_t10", trim.apply(special).apply(Optional.of(slime)));
		StyleRenderer.overrideClock(50.0);
		PixelImage rainbow50 = wornShot(context, world, dir, "worn_special_slime_night_t50", trim.apply(special).apply(Optional.of(slime)));
		requireDiffers("worn: special slime t=10 vs t=50", stand, rainbow10, rainbow50);
		requireDiffers("worn: special vs colored slime t=10", stand, rainbow10, green10);

		// Helmet (top of the stand) and boots (bottom) take different shades of the gradient at the same moment.
		int third = stand[3] / 3;
		int[] head = {stand[0], stand[1], stand[2], third};
		int[] feet = {stand[0], stand[1] + stand[3] - third, stand[2], third};
		for (Object[] shot : new Object[][] {{"colored", green10}, {"special", rainbow10}}) {
			PixelImage image = (PixelImage) shot[1];
			double[] top = meanColor(head, trimMask, stand, image);
			double[] bottom = meanColor(feet, trimMask, stand, image);
			double distance = Math.sqrt(sq(top[0] - bottom[0]) + sq(top[1] - bottom[1]) + sq(top[2] - bottom[2]));
			notes.add(String.format("slime %s t=10 mean trim color: helmet (%.0f,%.0f,%.0f) boots (%.0f,%.0f,%.0f), distance %.1f",
				shot[0], top[0], top[1], top[2], bottom[0], bottom[1], bottom[2], distance));
			if (!(distance > 6.0)) {
				failures.add("slime " + shot[0] + ": helmet and boots show the same shade (distance " + distance + ")");
			}
		}

		// ---- special pulsing (the rainbow preset, loop 280): two hues 40 ticks apart, at the same point of the curve ----
		StyleRenderer.overrideClock(10.0);
		PixelImage pulse10 = wornShot(context, world, dir, "worn_special_pulsing_night_t10", trim.apply(special).apply(Optional.of(pulsing)));
		StyleRenderer.overrideClock(50.0);
		PixelImage pulse50 = wornShot(context, world, dir, "worn_special_pulsing_night_t50", trim.apply(special).apply(Optional.of(pulsing)));
		requireOnlyOnTrim("worn: special pulsing t=10", stand, trimMask, plain, pulse10);
		double[] hueA = meanColor(stand, trimMask, stand, pulse10);
		double[] hueB = meanColor(stand, trimMask, stand, pulse50);
		double hueDistance = Math.sqrt(sq(hueA[0] - hueB[0]) + sq(hueA[1] - hueB[1]) + sq(hueA[2] - hueB[2]));
		notes.add(String.format("special pulsing mean trim color: t=10 (%.0f,%.0f,%.0f) t=50 (%.0f,%.0f,%.0f), distance %.1f",
			hueA[0], hueA[1], hueA[2], hueB[0], hueB[1], hueB[2], hueDistance));
		if (!(hueDistance > 10.0)) {
			failures.add("special pulsing: the hue one period later is the same (distance " + hueDistance + ")");
		}

		// ---- item frame (the item path held and dropped items share) ----
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)).forEach(ArmorStand::discard);
			player.level().setBlockAndUpdate(origin.offset(0, 1, 3), Blocks.STONE.defaultBlockState());
			player.level().addFreshEntity(new ItemFrame(player.level(), origin.offset(0, 1, 2), Direction.NORTH));
		});
		int[] center = {untrimmed.width() * 35 / 100, untrimmed.height() * 20 / 100, untrimmed.width() * 30 / 100, untrimmed.height() * 60 / 100};
		StyleRenderer.overrideClock(10.0);
		PixelImage frame10 = frameShot(context, world, dir, "frame_chestplate_slime_t10",
			trim.apply(colored).apply(Optional.of(slime)).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		PixelImage frameDust10 = frameShot(context, world, dir, "frame_dust_slime_t10", dust(Optional.of(slime)));
		StyleRenderer.overrideClock(50.0);
		PixelImage frame50 = frameShot(context, world, dir, "frame_chestplate_slime_t50",
			trim.apply(colored).apply(Optional.of(slime)).apply(new ItemStack(Items.IRON_CHESTPLATE)));
		PixelImage frameDust50 = frameShot(context, world, dir, "frame_dust_slime_t50", dust(Optional.of(slime)));
		requireDiffers("item frame: slime chestplate t=10 vs t=50", center, frame10, frame50);
		requireDiffers("item frame: slime dust t=10 vs t=50", center, frameDust10, frameDust50);
		notes.add("screenshots in " + dir);
	}

	private static double sq(double v) {
		return v * v;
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

	/** Mean RGB of the {@code mask} pixels (mask is over {@code full}) that lie inside the sub-region {@code sub}. */
	private static double[] meanColor(int[] sub, boolean[] mask, int[] full, PixelImage image) {
		double[] sum = new double[3];
		long n = 0;
		for (int y = sub[1]; y < sub[1] + sub[3]; y++) {
			for (int x = sub[0]; x < sub[0] + sub[2]; x++) {
				if (mask[(y - full[1]) * full[2] + (x - full[0])]) {
					int argb = image.argb()[y * image.width() + x];
					sum[0] += (argb >> 16) & 0xFF;
					sum[1] += (argb >> 8) & 0xFF;
					sum[2] += argb & 0xFF;
					n++;
				}
			}
		}
		if (n == 0) {
			return new double[] {0, 0, 0};
		}
		return new double[] {sum[0] / n, sum[1] / n, sum[2] / n};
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

	private void requireDiffers(String what, int[] r, PixelImage a, PixelImage b) {
		long mismatches = PixelImage.compareRegion(a, r[0], r[1], b, r[0], r[1], r[2], r[3]).mismatches();
		notes.add(what + ": " + mismatches + " px differ");
		if (mismatches == 0) {
			failures.add(what + ": identical, but should differ");
		}
	}
}
