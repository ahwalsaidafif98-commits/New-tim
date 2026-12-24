package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTexture;
import io.github.mackle449.trimsgalore.client.render.DustIcons;
import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.DustIconMapper;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.palette.Palette;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.TrimMaterials;

/**
 * Phase 2 step 5 acceptance: the trimming dust icon is vanilla's redstone shape recolored with the dust's blended
 * palette, built at runtime (nothing of redstone.png is in the repo).
 *
 * <ul>
 *   <li>Gold dust icon, read back from the GPU: same alpha shape as {@code textures/item/redstone.png}, equals the
 *       mapper's output for the vanilla gold palette, and only gold palette colors are visible.</li>
 *   <li>A 50/50 gold/lapis icon has the same shape but differs from both pure icons.</li>
 *   <li>Screenshot of an inventory row of dusts (gold, lapis, 50/50, 5-material mix) through the real model path;
 *       each slot must differ from the others.</li>
 * </ul>
 * Local only: it needs a real client, so it is not part of {@code ./gradlew build}.
 */
public class DustIconClientGameTest implements FabricClientGameTest {
	private static final Identifier GOLD_PALETTE = Identifier.withDefaultNamespace("trim/gold");
	private static final DustComposition GOLD = DustComposition.of(TrimMaterials.GOLD);
	private static final DustComposition LAPIS = DustComposition.of(TrimMaterials.LAPIS);
	private static final DustComposition HALF = DustComposition.blend(List.of(GOLD, LAPIS));
	private static final DustComposition MIX5 = DustComposition.blend(List.of(GOLD, LAPIS,
		DustComposition.of(TrimMaterials.DIAMOND), DustComposition.of(TrimMaterials.EMERALD), DustComposition.of(TrimMaterials.AMETHYST)));

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			try {
				compareIcons(context);
			} finally {
				context.runOnClient(mc -> CustomTrimTextures.cache().clear());
			}
			screenshotRow(context, world);
		}
		String report = String.join("; ", notes);
		System.out.println("[DustIcon] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Dust icon FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private static PixelImage sourceImage(Minecraft mc) {
		Identifier file = DustIcons.SOURCE_TEXTURE.withPath(p -> "textures/" + p + ".png");
		try (InputStream in = mc.getResourceManager().getResourceOrThrow(file).open(); NativeImage image = NativeImage.read(in)) {
			return new PixelImage(image.getWidth(), image.getHeight(), image.getPixels());
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read " + file, e);
		}
	}

	private static GpuTexture iconTexture(Minecraft mc, TrimPalette palette) {
		CustomTrimTextureCache.Key key = new CustomTrimTextureCache.Key(DustIcons.SOURCE_TEXTURE, palette,
			CustomTrimTextureCache.Kind.DUST_ICON);
		return CustomTrimTextures.cache().getOrBuild(mc.getResourceManager(), key)
			.map(e -> mc.getTextureManager().getTexture(e.textureLocation()).getTexture())
			.orElseThrow(() -> new IllegalStateException("no icon texture for " + palette));
	}

	private record Setup(PixelImage source, TrimPalette vanillaGold, TrimPalette gold, TrimPalette half, TrimPalette lapis) {
	}

	private void compareIcons(ClientGameTestContext context) {
		Setup setup = context.computeOnClient(mc -> {
			TrimPalette vanillaGold;
			try {
				vanillaGold = PixelImage.toTrimPalette(Palette.load(mc.getResourceManager().getResourceOrThrow(Palette.ID_CONVERTER.idToFile(GOLD_PALETTE))));
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
			return new Setup(sourceImage(mc), vanillaGold,
				BlendPaletteResolver.resolve(GOLD, Optional.empty()).orElseThrow(),
				BlendPaletteResolver.resolve(HALF, Optional.empty()).orElseThrow(),
				BlendPaletteResolver.resolve(LAPIS, Optional.empty()).orElseThrow());
		});
		if (!setup.vanillaGold().equals(setup.gold())) {
			failures.add("resolver gold palette " + setup.gold() + " differs from vanilla gold " + setup.vanillaGold());
		}
		List<GpuReadback.Pending> pending = context.computeOnClient(mc -> List.of(
			GpuReadback.start(iconTexture(mc, setup.gold())),
			GpuReadback.start(iconTexture(mc, setup.half())),
			GpuReadback.start(iconTexture(mc, setup.lapis()))));
		context.waitFor(mc -> pending.stream().allMatch(GpuReadback.Pending::isDone));
		PixelImage gold = pending.get(0).get();
		PixelImage half = pending.get(1).get();
		PixelImage lapis = pending.get(2).get();

		PixelImage source = setup.source();
		var shades = DustIconMapper.shadeIndices(source.argb());
		int indices = new HashSet<>(shades.values()).size();
		notes.add("redstone source " + source.width() + "x" + source.height() + ", " + shades.size() + " opaque shades -> " + indices
			+ " palette indices");
		if (indices < 2) {
			failures.add("redstone source mapped to " + indices + " palette index(es): nothing to test");
		}
		if (gold.width() != source.width() || gold.height() != source.height()) {
			failures.add("gold icon is " + gold.width() + "x" + gold.height() + ", source " + source.width() + "x" + source.height());
			return;
		}

		PixelImage expected = new PixelImage(source.width(), source.height(), DustIconMapper.remap(source.argb(), setup.vanillaGold()));
		PixelImage.Diff goldDiff = PixelImage.compare(expected, gold);
		notes.add("gold icon vs redstone recolored with vanilla gold: " + goldDiff.describe());
		if (!goldDiff.identical()) {
			failures.add("gold dust icon differs from the redstone shape recolored with gold: " + goldDiff.describe());
		}
		Set<Integer> goldColors = new HashSet<>(setup.vanillaGold().colors());
		for (int i = 0; i < source.argb().length; i++) {
			int s = source.argb()[i];
			int g = gold.argb()[i];
			if ((s >>> 24) != (g >>> 24)) {
				failures.add("gold icon alpha at pixel " + i + " is " + (g >>> 24) + ", source " + (s >>> 24));
				break;
			}
			if ((g >>> 24) != 0 && !goldColors.contains(g)) {
				failures.add("gold icon pixel " + i + " " + PixelImage.hex(g) + " is not a gold palette color");
				break;
			}
		}
		for (PixelImage other : List.of(half, lapis)) {
			for (int i = 0; i < source.argb().length; i++) {
				if ((source.argb()[i] >>> 24) != (other.argb()[i] >>> 24)) {
					failures.add("an icon's alpha shape differs from the source at pixel " + i);
					break;
				}
			}
		}
		if (PixelImage.compare(gold, half).identical() || PixelImage.compare(lapis, half).identical()) {
			failures.add("the 50/50 icon is identical to a pure gold or lapis icon");
		}
		notes.add("50/50 icon differs from gold in " + PixelImage.compare(gold, half).mismatches() + " px, from lapis in "
			+ PixelImage.compare(lapis, half).mismatches() + " px");
	}

	private void screenshotRow(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("dust-icon-screenshots");
		world.getServer().runCommand("gamemode survival @p");
		context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});
		List<DustComposition> row = List.of(GOLD, LAPIS, HALF, MIX5);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			for (int i = 0; i < row.size(); i++) {
				ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
				dust.set(TrimsGaloreComponents.DUST.get(), row.get(i));
				player.getInventory().setItem(9 + i, dust);
			}
		});
		context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(10);
		Path file = context.takeScreenshot(TestScreenshotOptions.of("inventory_dust_row").disableCounterPrefix().withDestinationDir(dir));
		// x, y of inventory slot 9's 16x16 icon, its size and the slot pitch, all in framebuffer pixels
		int[] geometry = context.computeOnClient(mc -> {
			int scale = (int) mc.getWindow().getGuiScale();
			int left = (mc.getWindow().getGuiScaledWidth() - 176) / 2;
			int top = (mc.getWindow().getGuiScaledHeight() - 166) / 2;
			return new int[] {(left + 8) * scale, (top + 84) * scale, 16 * scale, 18 * scale};
		});
		context.setScreen(() -> null);
		try (InputStream in = Files.newInputStream(file); NativeImage shot = NativeImage.read(in)) {
			PixelImage image = new PixelImage(shot.getWidth(), shot.getHeight(), shot.getPixels());
			int size = geometry[2];
			List<PixelImage> icons = new ArrayList<>();
			for (int i = 0; i < row.size(); i++) {
				int[] crop = new int[size * size];
				for (int dy = 0; dy < size; dy++) {
					for (int dx = 0; dx < size; dx++) {
						crop[dy * size + dx] = image.get(geometry[0] + i * geometry[3] + dx, geometry[1] + dy);
					}
				}
				icons.add(new PixelImage(size, size, crop));
			}
			for (int a = 0; a < icons.size(); a++) {
				for (int b = a + 1; b < icons.size(); b++) {
					if (PixelImage.compare(icons.get(a), icons.get(b)).identical()) {
						failures.add("inventory dust slots " + a + " and " + b + " render identically");
					}
				}
			}
			notes.add("screenshot " + file);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read screenshot " + file, e);
		}
	}
}
