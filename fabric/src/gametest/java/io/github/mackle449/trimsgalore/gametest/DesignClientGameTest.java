package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.ArmorTrimTextures;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.PieceRegions;
import io.github.mackle449.trimsgalore.trim.ResolvedTrim;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;

/**
 * Drawn-design rendering (phase 4 step 2), on a worn armor stand at night (no light noise):
 * <ul>
 *   <li>Each of the four pieces wears its part of a fixed design. A design drawing only the front faces changes a
 *       subset of the screen pixels that the full design changes (pixels only inside drawn cells), and fewer of them.</li>
 *   <li>The generated texture read back from the real cache (the same base + palette lookup the mixin does): alpha is
 *       non-zero exactly on the drawn cells, and a pinned cell reads back the palette's color for its shade.</li>
 *   <li>A pulsing design differs between two game times (clock pinned with {@link StyleRenderer#overrideClock}).</li>
 * </ul>
 * Local only (needs a real client; not part of {@code ./gradlew build}).
 */
public class DesignClientGameTest implements FabricClientGameTest {
	/** Eight distinct opaque colors, so every shade is identifiable. */
	private static final TrimPalette PALETTE = TrimPalette.of(
		0xFFFF3030, 0xFFFF9030, 0xFFFFE030, 0xFF40E040, 0xFF30D8D8, 0xFF3070FF, 0xFFB040FF, 0xFFFF40B0);
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final Map<EquipmentSlot, Item> ARMOR = Map.of(
		EquipmentSlot.HEAD, Items.IRON_HELMET, EquipmentSlot.CHEST, Items.IRON_CHESTPLATE,
		EquipmentSlot.LEGS, Items.IRON_LEGGINGS, EquipmentSlot.FEET, Items.IRON_BOOTS);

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
		System.out.println("[Design] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Design rendering FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	/** The cells of every piece: all faces drawn (or only the front faces), plus pins in each front face's first row. */
	static TrimDesign design(boolean frontOnly) {
		Cells l1 = Cells.empty();
		Cells l2 = Cells.empty();
		for (EquipmentSlot slot : SLOTS) {
			List<PieceRegions.Region> regions = PieceRegions.regions(slot);
			for (int i = 0; i < regions.size(); i++) {
				PieceRegions.Region r = regions.get(i);
				boolean front = i % 6 == 3;
				if (frontOnly && !front) {
					continue;
				}
				Cells cells = r.layer() == 1 ? l1 : l2;
				for (int y = r.y(); y < r.y() + r.h(); y++) {
					for (int x = r.x(); x < r.x() + r.w(); x++) {
						boolean pin = front && y == r.y() && x - r.x() < 8;
						cells = cells.with(x, y, pin ? Cells.pinned(x - r.x()) : Cells.DRAWN);
					}
				}
				if (r.layer() == 1) {
					l1 = cells;
				} else {
					l2 = cells;
				}
			}
		}
		return TrimDesign.of(l1, l2);
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("design-screenshots");
		Holder<TrimStyle> pulsing = world.getServer().computeOnServer(s ->
			s.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id("pulsing"))));
		int period = ((StyleEffect.Pulsing) pulsing.value().effect()).periodTicks();
		TrimDesign full = design(false);
		TrimDesign front = design(true);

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
		int blockLight = context.computeOnClient(mc -> mc.level.getBrightness(LightLayer.BLOCK, origin.offset(0, 1, 3)));
		if (blockLight != 0) {
			failures.add("scene is not dark: block light " + blockLight + " at the stand");
		}

		StyleRenderer.overrideClock(0.0);
		PixelImage bare = wornShot(context, world, dir, "worn_untrimmed", null, Optional.empty());
		int[] r = {bare.width() * 30 / 100, bare.height() * 8 / 100, bare.width() * 40 / 100, bare.height() * 88 / 100};
		PixelImage bare2 = wornShot(context, world, dir, "worn_untrimmed_2", null, Optional.empty());
		PixelImage fullShot = wornShot(context, world, dir, "worn_design_full", full, Optional.empty());
		PixelImage frontShot = wornShot(context, world, dir, "worn_design_front_only", front, Optional.empty());

		// Pixels the trim changed, as sets over the region.
		boolean[] fullMask = changed(r, bare, bare2, fullShot);
		boolean[] frontMask = changed(r, bare, bare2, frontShot);
		long fullCount = count(fullMask);
		long frontCount = count(frontMask);
		long outside = 0;
		for (int i = 0; i < frontMask.length; i++) {
			if (frontMask[i] && !fullMask[i]) {
				outside++;
			}
		}
		notes.add("design pixels: full " + fullCount + ", front-only " + frontCount + ", front-only outside full " + outside);
		if (fullCount < 300) {
			failures.add("the full design must change >= 300 px of the stand, got " + fullCount);
		}
		if (frontCount < 100 || frontCount >= fullCount) {
			failures.add("front-only design must change 100.." + (fullCount - 1) + " px, got " + frontCount);
		}
		if (outside != 0) {
			failures.add(outside + " px changed by the front-only design are not changed by the full design");
		}

		// Texture readback: alpha exactly on the drawn cells; pins read back the palette color of their shade.
		for (EquipmentSlot slot : SLOTS) {
			TrimDesign part = full.partFor(slot).orElseThrow();
			int layer = PieceRegions.regions(slot).get(0).layer();
			EquipmentClientInfo.LayerType type = layer == 2
				? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID;
			int[] pixels = context.computeOnClient(mc -> readBack(mc, part, type));
			Cells cells = part.layer(layer);
			long bad = 0;
			long pinnedBad = 0;
			long pinned = 0;
			for (int y = 0; y < Cells.HEIGHT; y++) {
				for (int x = 0; x < Cells.WIDTH; x++) {
					int v = cells.get(x, y);
					int px = pixels[y * Cells.WIDTH + x];
					if ((v == Cells.EMPTY) != ((px >>> 24) == 0)) {
						bad++;
					}
					if (v >= 2) {
						pinned++;
						if (px != PALETTE.color(v - 2)) {
							pinnedBad++;
						}
					}
				}
			}
			notes.add(slot + " texture: " + bad + " alpha mismatches, " + pinned + " pinned cells, " + pinnedBad + " wrong");
			if (bad != 0) {
				failures.add(slot + ": texture alpha differs from the drawn cells at " + bad + " cells");
			}
			if (pinned == 0 || pinnedBad != 0) {
				failures.add(slot + ": pinned cells must read back the palette color (" + pinnedBad + " of " + pinned + " wrong)");
			}
		}

		// Pulsing: the shaded design's palette slides, so the worn trim differs between two game times.
		StyleRenderer.overrideClock(0.0);
		PixelImage pulseStart = wornShot(context, world, dir, "worn_design_pulsing_t0", full, Optional.of(pulsing));
		StyleRenderer.overrideClock(period / 2.0);
		PixelImage pulseHalf = wornShot(context, world, dir, "worn_design_pulsing_half", full, Optional.of(pulsing));
		long pulseDiff = PixelImage.compareRegion(pulseStart, r[0], r[1], pulseHalf, r[0], r[1], r[2], r[3]).mismatches();
		notes.add("pulsing design: " + pulseDiff + " px differ between t=0 and half period");
		if (pulseDiff < 100) {
			failures.add("pulsing design must differ between two times (>= 100 px), got " + pulseDiff);
		}
		StyleRenderer.overrideClock(0.0);
		notes.add("screenshots in " + dir);
	}

	/** The generated + palettized texture of one part, as ARGB (row-major 64x32), via the lookup the mixin performs. */
	private static int[] readBack(Minecraft mc, TrimDesign part, EquipmentClientInfo.LayerType type) {
		ResolvedTrim trim = new ResolvedTrim(new PatternSource.Design(part), new PaletteSource.Colors(PALETTE), Optional.empty());
		Identifier base = ArmorTrimTextures.baseTexture(trim, type);
		CustomTrimTextureCache.Entry entry = CustomTrimTextures.cache().getOrBuild(mc.getResourceManager(), base, PALETTE).orElseThrow();
		DynamicTexture texture = (DynamicTexture) mc.getTextureManager().getTexture(entry.textureLocation());
		NativeImage image = texture.getPixels();
		int[] out = new int[Cells.COUNT];
		for (int y = 0; y < Cells.HEIGHT; y++) {
			for (int x = 0; x < Cells.WIDTH; x++) {
				out[y * Cells.WIDTH + x] = image.getPixel(x, y);
			}
		}
		return out;
	}

	private PixelImage wornShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, String name,
		TrimDesign design, Optional<Holder<TrimStyle>> style) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			ArmorStand stand = player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)).get(0);
			for (EquipmentSlot slot : SLOTS) {
				ItemStack stack = new ItemStack(ARMOR.get(slot));
				if (design != null) {
					stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(
						new PatternSource.Design(design.partFor(slot).orElseThrow()), new PaletteSource.Colors(PALETTE), style));
				}
				stand.setItemSlot(slot, stack);
			}
		});
		context.waitTicks(10);
		world.getConnection().waitForChunksRender();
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

	/** Pixels where {@code b} differs from {@code a}, ignoring noise: pixels that differ between two untrimmed shots ({@code a}, {@code a2}). */
	private static boolean[] changed(int[] r, PixelImage a, PixelImage a2, PixelImage b) {
		boolean[] out = new boolean[r[2] * r[3]];
		for (int y = 0; y < r[3]; y++) {
			for (int x = 0; x < r[2]; x++) {
				out[y * r[2] + x] = a.get(r[0] + x, r[1] + y) == a2.get(r[0] + x, r[1] + y)
					&& a.get(r[0] + x, r[1] + y) != b.get(r[0] + x, r[1] + y);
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
}
