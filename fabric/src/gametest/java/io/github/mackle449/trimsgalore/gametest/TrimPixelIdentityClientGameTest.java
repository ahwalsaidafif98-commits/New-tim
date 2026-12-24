package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTexture;
import io.github.mackle449.trimsgalore.client.render.ArmorTrimTextures;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.ItemTrimLayers;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.command.TrimsGaloreCommands;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.client.resources.palette.Palette;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/**
 * Phase 1 acceptance: vanilla trims render pixel-identical through our custom-palette path.
 *
 * <p>"Our path" is a {@link PaletteSource.Colors} palette holding a vanilla material palette's exact 8 colors;
 * "vanilla" is {@code PalettedTextureManager.getOrPrepare} (armor) and the baked items-atlas
 * {@code paletted_permutations} sprite (icons). Armor and icon textures are compared by exhaustive GPU readback;
 * one screenshot pair (worn armor, inventory icon) covers the render path (mixin hook, UVs, icon geometry).
 * Local only: it needs a real client, so it is not part of {@code ./gradlew build}.
 */
public class TrimPixelIdentityClientGameTest implements FabricClientGameTest {
	private static final String ARMOR_PATTERN_DIR = "textures/trims/entity/humanoid";
	private static final String PALETTE_DIR = "textures/palettes/trim";
	private static final EquipmentSlot[] ICON_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final int MAX_LISTED_FAILURES = 20;

	private final List<String> failures = new ArrayList<>();
	private final List<String> screenshotNotes = new ArrayList<>();
	private long armorCompared;
	private long armorPixels;
	private long iconCompared;
	private long iconPixels;
	private long iconIgnored;
	private int iconPaletteSkipped;
	private int armorPatterns;
	/** A trim must change at least this many pixels vs the untrimmed baseline in each screenshot region. */
	private static final long MIN_BASELINE_DIFF = 100;

	@Override
	public void runTest(ClientGameTestContext context) {
		compareTextures(context);
		compareScreenshots(context);

		String report = "armor textures compared: " + armorCompared + " (" + armorPixels + " pixels); item icons compared: "
			+ iconCompared + " (" + iconPixels + " pixels, " + iconIgnored + " fully transparent ignored, " + iconPaletteSkipped + " slot/palette pairs without a baked sprite skipped); "
			+ String.join("; ", screenshotNotes);
		System.out.println("[TrimPixelIdentity] " + report);
		if (!failures.isEmpty()) {
			StringBuilder sb = new StringBuilder("Trim pixel identity FAILED: ").append(failures.size())
				.append(" mismatching combination(s). ").append(report);
			for (int i = 0; i < Math.min(failures.size(), MAX_LISTED_FAILURES); i++) {
				sb.append("\n  ").append(failures.get(i));
			}
			if (failures.size() > MAX_LISTED_FAILURES) {
				sb.append("\n  ... ").append(failures.size() - MAX_LISTED_FAILURES).append(" more");
			}
			throw new AssertionError(sb.toString());
		}
	}

	// ---- (a) + (b): exhaustive texture readback ------------------------------------------------------------

	/** Combos per round; below the cache's LRU bound so no entry is evicted before its readback is queued. */
	private static final int BATCH = 128;

	private record ArmorCombo(String label, Identifier base, TrimPalette palette, PalettedTextureManager.Handle handle) {
	}

	private record IconCombo(String label, Identifier base, TrimPalette palette, TextureAtlasSprite sprite) {
	}

	private record Key(Identifier base, TrimPalette palette) {
	}

	/** Starts a readback per texture on the render thread (nulls stay null), then waits for all of them. */
	private static List<PixelImage> readAll(ClientGameTestContext context, Function<Minecraft, List<GpuTexture>> textures) {
		List<GpuReadback.Pending> pending = context.computeOnClient(mc -> {
			List<GpuReadback.Pending> list = new ArrayList<>();
			for (GpuTexture texture : textures.apply(mc)) {
				list.add(texture == null ? null : GpuReadback.start(texture));
			}
			return list;
		});
		context.waitFor(mc -> pending.stream().allMatch(p -> p == null || p.isDone()));
		List<PixelImage> images = new ArrayList<>();
		for (GpuReadback.Pending p : pending) {
			images.add(p == null ? null : p.get());
		}
		return images;
	}

	private void compareTextures(ClientGameTestContext context) {
		Map<Identifier, TrimPalette> palettes = context.computeOnClient(mc -> loadPalettes(mc.getResourceManager()));
		if (palettes.isEmpty()) {
			failures.add("no palettes found under " + PALETTE_DIR);
			return;
		}
		try {
			compareArmor(context, palettes);
			compareIcons(context, palettes);
		} finally {
			context.runOnClient(mc -> CustomTrimTextures.cache().clear()); // releases every texture this test built
		}
	}

	private void compareArmor(ClientGameTestContext context, Map<Identifier, TrimPalette> palettes) {
		List<ArmorCombo> combos = context.computeOnClient(mc -> {
			List<Identifier> patterns = listNames(mc.getResourceManager(), ARMOR_PATTERN_DIR);
			armorPatterns = patterns.size();
			PalettedTextureManager vanilla = mc.getPalettedTextureManager();
			List<ArmorCombo> list = new ArrayList<>();
			// Prepare every vanilla handle first: allocating atlas slots can change the backing textures.
			for (EquipmentClientInfo.LayerType layer : new EquipmentClientInfo.LayerType[] {
				EquipmentClientInfo.LayerType.HUMANOID, EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS}) {
				for (Identifier pattern : patterns) {
					Identifier base = ArmorTrimTextures.baseTexture(pattern, layer.trimAssetPrefix());
					for (Map.Entry<Identifier, TrimPalette> palette : palettes.entrySet()) {
						String label = "armor " + layer + " " + pattern + " + " + palette.getKey();
						list.add(new ArmorCombo(label, base, palette.getValue(), vanilla.getOrPrepare(base, palette.getKey())));
					}
				}
			}
			return list;
		});
		if (armorPatterns < 1) {
			failures.add("no armor patterns found under " + ARMOR_PATTERN_DIR);
			return;
		}
		List<Identifier> atlasIds = combos.stream().map(c -> c.handle().textureLocation()).distinct().toList();
		List<PixelImage> atlasImages = readAll(context,
			mc -> atlasIds.stream().map(id -> mc.getTextureManager().getTexture(id).getTexture()).toList());
		Map<Identifier, PixelImage> atlases = new TreeMap<>();
		for (int i = 0; i < atlasIds.size(); i++) {
			atlases.put(atlasIds.get(i), atlasImages.get(i));
		}

		for (int from = 0; from < combos.size(); from += BATCH) {
			List<ArmorCombo> batch = combos.subList(from, Math.min(combos.size(), from + BATCH));
			List<PixelImage> ours = readAll(context,
				mc -> ourTextures(mc, batch.stream().map(c -> new Key(c.base(), c.palette())).toList()));
			for (int i = 0; i < batch.size(); i++) {
				ArmorCombo combo = batch.get(i);
				PalettedTextureManager.Handle handle = combo.handle();
				PixelImage atlas = atlases.get(handle.textureLocation());
				int x = Math.round(handle.getU(0f) * atlas.width());
				int y = Math.round(handle.getV(0f) * atlas.height());
				int w = Math.round((handle.getU(1f) - handle.getU(0f)) * atlas.width());
				int h = Math.round((handle.getV(1f) - handle.getV(0f)) * atlas.height());
				PixelImage.Diff diff = diffOrNull(combo.label(), atlas, x, y, w, h, ours.get(i), combo.base(), false);
				if (diff != null) {
					armorCompared++;
					armorPixels += diff.total();
				}
			}
			context.runOnClient(mc -> CustomTrimTextures.cache().clear());
		}
		long expected = 2L * armorPatterns * palettes.size();
		if (armorCompared != expected) {
			failures.add("armor: compared " + armorCompared + " textures, expected 2 layers x " + armorPatterns + " patterns x "
				+ palettes.size() + " palettes = " + expected);
		}
	}

	private void compareIcons(ClientGameTestContext context, Map<Identifier, TrimPalette> palettes) {
		List<IconCombo> combos = context.computeOnClient(mc -> {
			TextureAtlas atlas = (TextureAtlas) mc.getTextureManager().getTexture(TextureAtlas.LOCATION_ITEMS);
			List<IconCombo> list = new ArrayList<>();
			for (EquipmentSlot slot : ICON_SLOTS) {
				Identifier base = ItemTrimLayers.baseTexture(slot).orElseThrow();
				for (Map.Entry<Identifier, TrimPalette> palette : palettes.entrySet()) {
					String name = palette.getKey().getPath().substring("trim/".length());
					TextureAtlasSprite sprite = atlas.getSprite(base.withPath(p -> p + "_" + name));
					if (sprite == atlas.missingSprite()) {
						iconPaletteSkipped++;
					} else {
						list.add(new IconCombo("icon " + slot + " + " + palette.getKey(), base, palette.getValue(), sprite));
					}
				}
			}
			return list;
		});
		PixelImage atlas = readAll(context,
			mc -> List.of(mc.getTextureManager().getTexture(TextureAtlas.LOCATION_ITEMS).getTexture())).get(0);
		for (int from = 0; from < combos.size(); from += BATCH) {
			List<IconCombo> batch = combos.subList(from, Math.min(combos.size(), from + BATCH));
			List<PixelImage> ours = readAll(context,
				mc -> ourTextures(mc, batch.stream().map(c -> new Key(c.base(), c.palette())).toList()));
			for (int i = 0; i < batch.size(); i++) {
				IconCombo combo = batch.get(i);
				TextureAtlasSprite sprite = combo.sprite(); // located by UV: getX/getY point at the padding border, not the pixels
				PixelImage.Diff diff = diffOrNull(combo.label(), atlas, Math.round(sprite.getU0() * atlas.width()), Math.round(sprite.getV0() * atlas.height()),
					sprite.contents().width(), sprite.contents().height(), ours.get(i), combo.base(), true); // vanilla's atlas keeps RGB under alpha 0 (ours is 0); invisible
				if (diff != null) {
					iconCompared++;
					iconPixels += diff.total();
					iconIgnored += diff.ignored();
				}
			}
			context.runOnClient(mc -> CustomTrimTextures.cache().clear());
		}
		long expected = (long) ICON_SLOTS.length * palettes.size();
		if (iconCompared == 0) {
			failures.add("icons: no icon combination was compared");
		}
		if (iconCompared + iconPaletteSkipped != expected) {
			failures.add("icons: compared " + iconCompared + " + skipped " + iconPaletteSkipped + " != " + ICON_SLOTS.length
				+ " slots x " + palettes.size() + " palettes = " + expected);
		}
	}

	/** Builds our cache entries (render thread) and returns each one's GPU texture, or null if it could not be built. */
	private static List<GpuTexture> ourTextures(Minecraft mc, List<Key> keys) {
		CustomTrimTextureCache cache = CustomTrimTextures.cache();
		List<GpuTexture> textures = new ArrayList<>();
		for (Key key : keys) {
			Optional<CustomTrimTextureCache.Entry> entry = cache.getOrBuild(mc.getResourceManager(), key.base(), key.palette());
			textures.add(entry.map(e -> mc.getTextureManager().getTexture(e.textureLocation()).getTexture()).orElse(null));
		}
		return textures;
	}

	/** Compares vanilla's region with our image, recording any mismatch in {@link #failures}; null if not comparable. */
	private PixelImage.Diff diffOrNull(String label, PixelImage vanilla, int x, int y, int w, int h, PixelImage ours, Identifier base,
		boolean ignoreInvisibleRgb) {
		if (ours == null) {
			failures.add(label + ": our path built no texture for " + base);
			return null;
		}
		if (w != ours.width() || h != ours.height()) {
			failures.add(label + ": vanilla region is " + w + "x" + h + " but ours is " + ours.width() + "x" + ours.height());
			return null;
		}
		PixelImage.Diff diff = PixelImage.compareRegion(vanilla, x, y, ours, 0, 0, w, h, ignoreInvisibleRgb);
		if (!diff.identical()) {
			failures.add(label + ": " + diff.describe());
		}
		return diff;
	}

	/** Every vanilla material palette (incl. {@code *_darker}), keyed by palette id ({@code minecraft:trim/<name>}). */
	private static Map<Identifier, TrimPalette> loadPalettes(ResourceManager resources) {
		Map<Identifier, TrimPalette> palettes = new TreeMap<>();
		for (Map.Entry<Identifier, Resource> e : resources.listResources(PALETTE_DIR, id -> id.getPath().endsWith(".png")).entrySet()) {
			if (!e.getKey().getNamespace().equals("minecraft")) {
				continue;
			}
			try {
				palettes.put(Palette.ID_CONVERTER.fileToId(e.getKey()), PixelImage.toTrimPalette(Palette.load(e.getValue())));
			} catch (IOException | RuntimeException ex) {
				throw new IllegalStateException("Cannot read palette " + e.getKey(), ex);
			}
		}
		return palettes;
	}

	/** Pattern asset ids ({@code minecraft:<name>}) for every {@code <dir>/<name>.png}. */
	private static List<Identifier> listNames(ResourceManager resources, String dir) {
		List<Identifier> names = new ArrayList<>();
		for (Identifier file : resources.listResources(dir, id -> id.getPath().endsWith(".png")).keySet()) {
			if (file.getNamespace().equals("minecraft")) {
				String path = file.getPath();
				names.add(Identifier.withDefaultNamespace(path.substring(dir.length() + 1, path.length() - ".png".length())));
			}
		}
		names.sort(null);
		return names;
	}

	// ---- (c): screenshot pair ------------------------------------------------------------------------------

	private void compareScreenshots(ClientGameTestContext context) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("trim-identity-screenshots");
		TrimPalette gold = context.computeOnClient(mc -> loadPalettes(mc.getResourceManager()).get(Identifier.withDefaultNamespace("trim/gold")));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Holder<TrimPattern> sentry = world.getServer().computeOnServer(
				s -> s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY));
			Holder<TrimMaterial> goldMaterial = world.getServer().computeOnServer(
				s -> s.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.GOLD));
			Consumer<ItemStack> none = stack -> { };
			Consumer<ItemStack> vanillaTrim = stack -> stack.set(DataComponents.TRIM, new ArmorTrim(goldMaterial, sentry));
			Consumer<ItemStack> customTrim = stack -> TrimsGaloreCommands.applyTrim(stack, sentry, new PaletteSource.Colors(gold));

			// Stage world, camera and armor stand. Spectator keeps hands out of the picture.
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
			context.runOnClient(mc -> {
				if (!mc.gui.hud.isHidden()) {
					mc.gui.hud.toggle();
				}
			});

			// Worn armor: untrimmed baseline, vanilla trim, our trim.
			PixelImage worldBase = wornShot(context, world, dir, "armor_stand_untrimmed", none);
			PixelImage worldVanilla = wornShot(context, world, dir, "armor_stand_vanilla", vanillaTrim);
			PixelImage worldOurs = wornShot(context, world, dir, "armor_stand_custom", customTrim);
			// Only the stand's neighbourhood is compared: the horizon varies between shots (distant chunks load).
			int[] stand = {worldBase.width() * 38 / 100, worldBase.height() * 30 / 100, worldBase.width() * 24 / 100, worldBase.height() * 52 / 100};
			checkPair("worn armor", stand, worldBase, worldVanilla, worldOurs);

			// Inventory icons: survival with the inventory open (HUD stays hidden), cursor parked away from every slot.
			world.getServer().runCommand("gamemode survival @p");
			context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
			context.getInput().setCursorPos(2, 2);
			PixelImage guiBase = guiShot(context, world, dir, "inventory_untrimmed", none);
			PixelImage guiVanilla = guiShot(context, world, dir, "inventory_vanilla", vanillaTrim);
			PixelImage guiOurs = guiShot(context, world, dir, "inventory_custom", customTrim);
			// Only the two item slots are compared: the player model in the screen animates between shots.
			int[] slots = context.computeOnClient(mc -> {
				int scale = (int) mc.getWindow().getGuiScale();
				int left = (mc.getWindow().getGuiScaledWidth() - 176) / 2;
				int top = (mc.getWindow().getGuiScaledHeight() - 166) / 2;
				return new int[] {(left + 7) * scale, (top + 83) * scale, 38 * scale, 18 * scale}; // inventory slots 9 and 10
			});
			checkPair("inventory icons", slots, guiBase, guiVanilla, guiOurs);
			context.setScreen(() -> null);
		}
	}

	private PixelImage wornShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, String name,
		Consumer<ItemStack> trim) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			ArmorStand stand = player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)).get(0);
			ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
			ItemStack legs = new ItemStack(Items.DIAMOND_LEGGINGS);
			trim.accept(chest);
			trim.accept(legs);
			stand.setItemSlot(EquipmentSlot.CHEST, chest);
			stand.setItemSlot(EquipmentSlot.LEGS, legs);
		});
		context.waitTicks(10);
		// The horizon is in the compared region: let distant chunks finish rendering so it is the same in every shot.
		world.getConnection().waitForChunksRender();
		return shot(context, dir, name);
	}

	private PixelImage guiShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, String name,
		Consumer<ItemStack> trim) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
			ItemStack legs = new ItemStack(Items.DIAMOND_LEGGINGS);
			trim.accept(chest);
			trim.accept(legs);
			player.getInventory().setItem(9, chest);
			player.getInventory().setItem(10, legs);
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
			requireRendered(name, argb);
			return new PixelImage(image.getWidth(), image.getHeight(), argb);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read screenshot " + file, e);
		}
	}

	/**
	 * A screenshot of one flat color means the client drew nothing (seen as all-black frames when the game window
	 * does not render), so every region comparison would be meaningless: fail with that cause instead.
	 */
	private static void requireRendered(String name, int[] argb) {
		for (int pixel : argb) {
			if (pixel != argb[0]) {
				return;
			}
		}
		throw new AssertionError("screenshot " + name + " is one flat color (" + PixelImage.hex(argb[0])
			+ "): the client rendered nothing, so no trim can be compared. Is the game window drawing at all?");
	}

	/**
	 * Within {@code region} ({x, y, w, h}): vanilla must differ from the untrimmed baseline (by at least MIN_BASELINE_DIFF pixels, else
	 * nothing was tested) and ours must equal vanilla exactly.
	 */
	private void checkPair(String what, int[] region, PixelImage untrimmed, PixelImage vanilla, PixelImage ours) {
		PixelImage.Diff baseline = PixelImage.compareRegion(untrimmed, region[0], region[1], vanilla, region[0], region[1], region[2], region[3]);
		if (baseline.mismatches() < MIN_BASELINE_DIFF) {
			failures.add("screenshot " + what + ": vanilla trim changes only " + baseline.mismatches()
				+ " px vs the untrimmed baseline (need >= " + MIN_BASELINE_DIFF + "), so the region may not contain the trim");
		}
		PixelImage.Diff diff = PixelImage.compareRegion(vanilla, region[0], region[1], ours, region[0], region[1], region[2], region[3]);
		screenshotNotes.add("screenshot " + what + " vanilla vs custom, region " + region[2] + "x" + region[3] + " at (" + region[0] + ","
			+ region[1] + "): " + diff.describe() + " (trim changes " + baseline.mismatches() + " px vs untrimmed)");
		if (!diff.identical()) {
			failures.add("screenshot " + what + " (sentry + gold, vanilla vs custom): " + diff.describe());
		}
	}
}
