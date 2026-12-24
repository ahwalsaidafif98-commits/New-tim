package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTexture;
import io.github.mackle449.trimsgalore.client.render.ArmorTrimTextures;
import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextureCache;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.ItemTrimLayers;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.command.TrimsGaloreCommands;
import io.github.mackle449.trimsgalore.trim.DustComposition;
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
import java.util.stream.Stream;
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
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/**
 * Phase 2 step 4 acceptance: {@code PaletteSource.Blend} (dust) trims render through the real resolver.
 *
 * <ul>
 *   <li>Dust {gold:840} on iron armor equals vanilla {@code minecraft:trim} gold, and on gold armor equals vanilla
 *       gold-on-gold (the {@code gold_darker} override): every armor pattern texture (both layers) and every icon
 *       slot by GPU readback, plus a worn + inventory screenshot of the real render path (mixin, icon wrapper).</li>
 *   <li>Dust {gold:420, lapis:420} is non-empty and differs from both pure palettes (no vacuous pass).</li>
 * </ul>
 * The armor stacks carry only {@code trimsgalore:trim} (no {@code minecraft:trim}), as smithing writes them.
 * Local only: it needs a real client, so it is not part of {@code ./gradlew build}.
 */
public class BlendTrimClientGameTest implements FabricClientGameTest {
	private static final String ARMOR_PATTERN_DIR = "textures/trims/entity/humanoid";
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final EquipmentClientInfo.LayerType[] LAYERS = {
		EquipmentClientInfo.LayerType.HUMANOID, EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS};
	private static final Identifier GOLD_PALETTE = Identifier.withDefaultNamespace("trim/gold");
	private static final Identifier GOLD_DARKER_PALETTE = Identifier.withDefaultNamespace("trim/gold_darker");
	private static final Identifier LAPIS_PALETTE = Identifier.withDefaultNamespace("trim/lapis");
	private static final DustComposition GOLD = DustComposition.of(TrimMaterials.GOLD);
	private static final DustComposition HALF = DustComposition.blend(List.of(GOLD, DustComposition.of(TrimMaterials.LAPIS)));
	/** A trim must change at least this many pixels vs the untrimmed baseline in each screenshot region. */
	private static final long MIN_BASELINE_DIFF = 100;
	private static final int MAX_LISTED_FAILURES = 20;

	/** An armor material: its equipment asset, items per slot, and the vanilla palette gold trims use on it. */
	private record Armor(String name, Identifier asset, Map<EquipmentSlot, Item> items, Identifier goldPalette) {
		Item item(EquipmentSlot slot) {
			return items.get(slot);
		}
	}

	private static final Armor IRON = new Armor("iron", Identifier.withDefaultNamespace("iron"), Map.of(
		EquipmentSlot.HEAD, Items.IRON_HELMET, EquipmentSlot.CHEST, Items.IRON_CHESTPLATE,
		EquipmentSlot.LEGS, Items.IRON_LEGGINGS, EquipmentSlot.FEET, Items.IRON_BOOTS), GOLD_PALETTE);
	private static final Armor GOLDEN = new Armor("gold", Identifier.withDefaultNamespace("gold"), Map.of(
		EquipmentSlot.HEAD, Items.GOLDEN_HELMET, EquipmentSlot.CHEST, Items.GOLDEN_CHESTPLATE,
		EquipmentSlot.LEGS, Items.GOLDEN_LEGGINGS, EquipmentSlot.FEET, Items.GOLDEN_BOOTS), GOLD_DARKER_PALETTE);

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			try {
				checkResolvedPalettes(context);
				compareArmorTextures(context);
				compareIcons(context);
			} finally {
				context.runOnClient(mc -> CustomTrimTextures.cache().clear());
			}
			compareScreenshots(context, world);
		}
		String report = String.join("; ", notes);
		System.out.println("[BlendTrim] " + report);
		if (!failures.isEmpty()) {
			StringBuilder sb = new StringBuilder("Blend trim rendering FAILED: ").append(failures.size()).append(" problem(s). ").append(report);
			for (int i = 0; i < Math.min(failures.size(), MAX_LISTED_FAILURES); i++) {
				sb.append("\n  ").append(failures.get(i));
			}
			if (failures.size() > MAX_LISTED_FAILURES) {
				sb.append("\n  ... ").append(failures.size() - MAX_LISTED_FAILURES).append(" more");
			}
			throw new AssertionError(sb.toString());
		}
	}

	// ---- resolved palettes --------------------------------------------------------------------------------

	private static TrimPalette vanillaPalette(Minecraft mc, Identifier id) {
		try {
			return PixelImage.toTrimPalette(Palette.load(mc.getResourceManager().getResourceOrThrow(Palette.ID_CONVERTER.idToFile(id))));
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read palette " + id, e);
		}
	}

	/** A client-side stack carrying only {@code trimsgalore:trim} (sentry + Blend), like a smithed dust trim. */
	private static ItemStack dustStack(Minecraft mc, Item item, DustComposition composition) {
		Holder<TrimPattern> sentry = mc.level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY);
		ItemStack stack = new ItemStack(item);
		TrimsGaloreCommands.applyTrim(stack, sentry, new PaletteSource.Blend(composition));
		return stack;
	}

	private void checkResolvedPalettes(ClientGameTestContext context) {
		List<String> problems = context.computeOnClient(mc -> {
			List<String> list = new ArrayList<>();
			TrimPalette gold = vanillaPalette(mc, GOLD_PALETTE);
			TrimPalette lapis = vanillaPalette(mc, LAPIS_PALETTE);
			for (Armor armor : List.of(IRON, GOLDEN)) {
				TrimPalette expected = vanillaPalette(mc, armor.goldPalette());
				Optional<TrimPalette> resolved = BlendPaletteResolver.resolve(GOLD, Optional.of(armor.asset()));
				if (!resolved.equals(Optional.of(expected))) {
					list.add("resolver: gold dust on " + armor.name() + " gave " + resolved + ", expected " + armor.goldPalette() + " " + expected);
				}
				for (EquipmentSlot slot : SLOTS) {
					ItemStack stack = dustStack(mc, armor.item(slot), GOLD);
					if (stack.has(DataComponents.TRIM)) {
						list.add("dust stack unexpectedly carries minecraft:trim");
					}
					Optional<TrimPalette> icon = ItemTrimLayers.customPalette(stack);
					if (!icon.equals(Optional.of(expected))) {
						list.add("icon palette: gold dust on " + stack.getItem() + " gave " + icon + ", expected " + expected);
					}
				}
			}
			TrimPalette half = BlendPaletteResolver.resolve(HALF, Optional.of(IRON.asset())).orElse(null);
			if (half == null || half.equals(gold) || half.equals(lapis)) {
				list.add("resolver: 50/50 gold/lapis gave " + half + ", which must exist and differ from gold " + gold + " and lapis " + lapis);
			}
			notes.add("50/50 gold/lapis palette " + (half == null ? "none" : half.colors().stream().map(PixelImage::hex).toList()));
			return list;
		});
		failures.addAll(problems);
	}

	// ---- armor textures -----------------------------------------------------------------------------------

	/** One armor texture: ours via ArmorTrimTextures.select (as the mixin calls it), and the vanilla handle(s) to compare. */
	private record ArmorCombo(String label, Identifier base, Identifier asset, DustComposition composition,
		PalettedTextureManager.Handle expected, PalettedTextureManager.Handle otherA, PalettedTextureManager.Handle otherB) {
	}

	private void compareArmorTextures(ClientGameTestContext context) {
		List<ArmorCombo> combos = context.computeOnClient(mc -> {
			PalettedTextureManager vanilla = mc.getPalettedTextureManager();
			List<ArmorCombo> list = new ArrayList<>();
			// Prepare every vanilla handle first: allocating atlas slots can change the backing textures.
			for (EquipmentClientInfo.LayerType layer : LAYERS) {
				for (Identifier pattern : listNames(mc, ARMOR_PATTERN_DIR)) {
					Identifier base = ArmorTrimTextures.baseTexture(pattern, layer.trimAssetPrefix());
					for (Armor armor : List.of(IRON, GOLDEN)) {
						list.add(new ArmorCombo("armor " + layer + " " + pattern + " gold dust on " + armor.name(), base, armor.asset(), GOLD,
							vanilla.getOrPrepare(base, armor.goldPalette()), null, null));
					}
					list.add(new ArmorCombo("armor " + layer + " " + pattern + " 50/50 dust on iron", base, IRON.asset(), HALF,
						null, vanilla.getOrPrepare(base, GOLD_PALETTE), vanilla.getOrPrepare(base, LAPIS_PALETTE)));
				}
			}
			return list;
		});
		if (combos.isEmpty()) {
			failures.add("no armor patterns found under " + ARMOR_PATTERN_DIR);
			return;
		}
		List<Identifier> atlasIds = combos.stream()
			.flatMap(c -> Stream.of(c.expected(), c.otherA(), c.otherB()))
			.filter(h -> h != null).map(PalettedTextureManager.Handle::textureLocation).distinct().toList();
		List<PixelImage> atlasImages = readAll(context, mc -> atlasIds.stream().map(id -> mc.getTextureManager().getTexture(id).getTexture()).toList());
		Map<Identifier, PixelImage> atlases = new TreeMap<>();
		for (int i = 0; i < atlasIds.size(); i++) {
			atlases.put(atlasIds.get(i), atlasImages.get(i));
		}

		int identical = 0;
		int mixed = 0;
		for (int from = 0; from < combos.size(); from += BATCH) {
			List<ArmorCombo> batch = combos.subList(from, Math.min(combos.size(), from + BATCH));
			List<PixelImage> ours = readAll(context, mc -> {
				List<GpuTexture> textures = new ArrayList<>();
				for (ArmorCombo combo : batch) {
					PalettedTextureManager.Handle handle = ArmorTrimTextures.select(new PaletteSource.Blend(combo.composition()),
						id -> mc.getPalettedTextureManager().getOrPrepare(combo.base(), id),
						colors -> CustomTrimTextures.cache().getOrBuild(mc.getResourceManager(), combo.base(), colors),
						composition -> BlendPaletteResolver.resolve(composition, Optional.of(combo.asset())),
						Optional.empty(), () -> null);
					textures.add(handle instanceof CustomTrimTextureCache.Entry entry
						? mc.getTextureManager().getTexture(entry.textureLocation()).getTexture() : null);
				}
				return textures;
			});
			for (int i = 0; i < batch.size(); i++) {
				ArmorCombo combo = batch.get(i);
				PixelImage image = ours.get(i);
				if (image == null) {
					failures.add(combo.label() + ": our path built no texture (fell back)");
					continue;
				}
				if (combo.expected() != null) {
					PixelImage.Diff diff = diffRegion(atlases, combo.expected(), image, false);
					if (diff == null || !diff.identical()) {
						failures.add(combo.label() + ": differs from vanilla: " + (diff == null ? "size mismatch" : diff.describe()));
					} else {
						identical++;
					}
				} else {
					long visible = visiblePixels(image);
					PixelImage.Diff vsGold = diffRegion(atlases, combo.otherA(), image, false);
					PixelImage.Diff vsLapis = diffRegion(atlases, combo.otherB(), image, false);
					if (visible == 0 || vsGold == null || vsGold.identical() || vsLapis == null || vsLapis.identical()) {
						failures.add(combo.label() + ": must be non-empty and differ from both pure palettes (visible " + visible
							+ ", vs gold " + (vsGold == null ? "size mismatch" : vsGold.describe())
							+ ", vs lapis " + (vsLapis == null ? "size mismatch" : vsLapis.describe()) + ")");
					} else {
						mixed++;
					}
				}
			}
			context.runOnClient(mc -> CustomTrimTextures.cache().clear());
		}
		notes.add("armor textures: " + identical + " gold-dust textures identical to vanilla, " + mixed + " 50/50 textures non-empty and distinct");
	}

	/** Combos per round; below the cache's LRU bound so no entry is evicted before its readback is queued. */
	private static final int BATCH = 128;

	private static PixelImage.Diff diffRegion(Map<Identifier, PixelImage> atlases, PalettedTextureManager.Handle handle, PixelImage ours,
		boolean ignoreInvisibleRgb) {
		PixelImage atlas = atlases.get(handle.textureLocation());
		int x = Math.round(handle.getU(0f) * atlas.width());
		int y = Math.round(handle.getV(0f) * atlas.height());
		int w = Math.round((handle.getU(1f) - handle.getU(0f)) * atlas.width());
		int h = Math.round((handle.getV(1f) - handle.getV(0f)) * atlas.height());
		if (w != ours.width() || h != ours.height()) {
			return null;
		}
		return PixelImage.compareRegion(atlas, x, y, ours, 0, 0, w, h, ignoreInvisibleRgb);
	}

	private static long visiblePixels(PixelImage image) {
		long count = 0;
		for (int argb : image.argb()) {
			if ((argb >>> 24) != 0) {
				count++;
			}
		}
		return count;
	}

	// ---- icons --------------------------------------------------------------------------------------------

	private record IconCombo(String label, Identifier base, TrimPalette palette, TextureAtlasSprite expected,
		TextureAtlasSprite otherA, TextureAtlasSprite otherB) {
	}

	private void compareIcons(ClientGameTestContext context) {
		List<String> setup = new ArrayList<>();
		List<IconCombo> combos = context.computeOnClient(mc -> {
			TextureAtlas atlas = (TextureAtlas) mc.getTextureManager().getTexture(TextureAtlas.LOCATION_ITEMS);
			Function<Identifier, TextureAtlasSprite> sprite = id -> {
				TextureAtlasSprite s = atlas.getSprite(id);
				if (s == atlas.missingSprite()) {
					setup.add("no baked icon sprite " + id);
					return null;
				}
				return s;
			};
			List<IconCombo> list = new ArrayList<>();
			for (EquipmentSlot slot : SLOTS) {
				Identifier base = ItemTrimLayers.baseTexture(slot).orElseThrow();
				for (Armor armor : List.of(IRON, GOLDEN)) {
					ItemStack stack = dustStack(mc, armor.item(slot), GOLD);
					// Vanilla's icon select: <slot>_trim_<palette name>, e.g. chestplate_trim_gold_darker.
					String name = armor.goldPalette().getPath().substring("trim/".length());
					list.add(new IconCombo("icon " + slot + " gold dust on " + armor.name(), base,
						ItemTrimLayers.customPalette(stack).orElse(null), sprite.apply(base.withPath(p -> p + "_" + name)), null, null));
				}
				ItemStack half = dustStack(mc, IRON.item(slot), HALF);
				list.add(new IconCombo("icon " + slot + " 50/50 dust on iron", base, ItemTrimLayers.customPalette(half).orElse(null),
					null, sprite.apply(base.withPath(p -> p + "_gold")), sprite.apply(base.withPath(p -> p + "_lapis"))));
			}
			return list;
		});
		failures.addAll(setup);
		PixelImage atlas = readAll(context, mc -> List.of(mc.getTextureManager().getTexture(TextureAtlas.LOCATION_ITEMS).getTexture())).get(0);
		List<PixelImage> ours = readAll(context, mc -> {
			List<GpuTexture> textures = new ArrayList<>();
			for (IconCombo combo : combos) {
				Optional<CustomTrimTextureCache.Entry> entry = combo.palette() == null ? Optional.empty()
					: CustomTrimTextures.cache().getOrBuild(mc.getResourceManager(), combo.base(), combo.palette());
				textures.add(entry.map(e -> mc.getTextureManager().getTexture(e.textureLocation()).getTexture()).orElse(null));
			}
			return textures;
		});
		int identical = 0;
		int mixed = 0;
		for (int i = 0; i < combos.size(); i++) {
			IconCombo combo = combos.get(i);
			PixelImage image = ours.get(i);
			if (image == null) {
				failures.add(combo.label() + ": no custom palette or texture (the icon would show untrimmed)");
				continue;
			}
			if (combo.otherA() == null && combo.otherB() == null) {
				if (combo.expected() == null) {
					continue; // missing sprite, already reported
				}
				// Vanilla's atlas keeps RGB under alpha 0 (ours is 0); invisible, so ignored.
				PixelImage.Diff diff = diffSprite(atlas, combo.expected(), image);
				if (diff == null || !diff.identical()) {
					failures.add(combo.label() + ": differs from vanilla: " + (diff == null ? "size mismatch" : diff.describe()));
				} else {
					identical++;
				}
			} else {
				long visible = visiblePixels(image);
				PixelImage.Diff vsGold = combo.otherA() == null ? null : diffSprite(atlas, combo.otherA(), image);
				PixelImage.Diff vsLapis = combo.otherB() == null ? null : diffSprite(atlas, combo.otherB(), image);
				if (visible == 0 || vsGold == null || vsGold.identical() || vsLapis == null || vsLapis.identical()) {
					failures.add(combo.label() + ": must be non-empty and differ from both pure palettes (visible " + visible + ")");
				} else {
					mixed++;
				}
			}
		}
		context.runOnClient(mc -> CustomTrimTextures.cache().clear());
		notes.add("icons: " + identical + " gold-dust icons identical to vanilla, " + mixed + " 50/50 icons non-empty and distinct");
	}

	/** Sprites are located by UV: getX/getY point at the padding border, not the pixels. */
	private static PixelImage.Diff diffSprite(PixelImage atlas, TextureAtlasSprite sprite, PixelImage ours) {
		if (sprite.contents().width() != ours.width() || sprite.contents().height() != ours.height()) {
			return null;
		}
		return PixelImage.compareRegion(atlas, Math.round(sprite.getU0() * atlas.width()), Math.round(sprite.getV0() * atlas.height()),
			ours, 0, 0, ours.width(), ours.height(), true);
	}

	// ---- shared readback ----------------------------------------------------------------------------------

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

	/** Pattern asset ids ({@code minecraft:<name>}) for every {@code <dir>/<name>.png}. */
	private static List<Identifier> listNames(Minecraft mc, String dir) {
		List<Identifier> names = new ArrayList<>();
		for (Identifier file : mc.getResourceManager().listResources(dir, id -> id.getPath().endsWith(".png")).keySet()) {
			if (file.getNamespace().equals("minecraft")) {
				String path = file.getPath();
				names.add(Identifier.withDefaultNamespace(path.substring(dir.length() + 1, path.length() - ".png".length())));
			}
		}
		names.sort(null);
		return names;
	}

	// ---- screenshots (real render path) -------------------------------------------------------------------

	private void compareScreenshots(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("blend-trim-screenshots");
		Holder<TrimPattern> sentry = world.getServer().computeOnServer(
			s -> s.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY));
		Function<ResourceKey<TrimMaterial>, Holder<TrimMaterial>> material = key -> world.getServer().computeOnServer(
			s -> s.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(key));
		Holder<TrimMaterial> goldMaterial = material.apply(TrimMaterials.GOLD);
		Holder<TrimMaterial> lapisMaterial = material.apply(TrimMaterials.LAPIS);
		Consumer<ItemStack> none = stack -> { };
		Consumer<ItemStack> vanillaGold = stack -> stack.set(DataComponents.TRIM, new ArmorTrim(goldMaterial, sentry));
		Consumer<ItemStack> vanillaLapis = stack -> stack.set(DataComponents.TRIM, new ArmorTrim(lapisMaterial, sentry));
		Consumer<ItemStack> goldDust = stack -> TrimsGaloreCommands.applyTrim(stack, sentry, new PaletteSource.Blend(GOLD));
		Consumer<ItemStack> halfDust = stack -> TrimsGaloreCommands.applyTrim(stack, sentry, new PaletteSource.Blend(HALF));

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

		// Worn armor. Only the stand's neighbourhood is compared: the horizon varies between shots (distant chunks load).
		for (Armor armor : List.of(IRON, GOLDEN)) {
			PixelImage base = wornShot(context, world, dir, armor, "worn_" + armor.name() + "_untrimmed", none);
			int[] stand = {base.width() * 38 / 100, base.height() * 30 / 100, base.width() * 24 / 100, base.height() * 52 / 100};
			PixelImage vanilla = wornShot(context, world, dir, armor, "worn_" + armor.name() + "_vanilla_gold", vanillaGold);
			PixelImage dust = wornShot(context, world, dir, armor, "worn_" + armor.name() + "_dust_gold", goldDust);
			checkIdentical("worn " + armor.name(), stand, base, vanilla, dust);
			if (armor == IRON) {
				PixelImage lapis = wornShot(context, world, dir, armor, "worn_iron_vanilla_lapis", vanillaLapis);
				PixelImage half = wornShot(context, world, dir, armor, "worn_iron_dust_gold_lapis_50_50", halfDust);
				checkDistinct("worn iron 50/50", stand, base, vanilla, lapis, half);
			}
		}

		// Inventory icons: survival with the inventory open (HUD stays hidden), cursor parked away from every slot.
		world.getServer().runCommand("gamemode survival @p");
		context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		context.getInput().setCursorPos(2, 2);
		// Only the two item slots are compared: the player model in the screen animates between shots.
		int[] slots = context.computeOnClient(mc -> {
			int scale = (int) mc.getWindow().getGuiScale();
			int left = (mc.getWindow().getGuiScaledWidth() - 176) / 2;
			int top = (mc.getWindow().getGuiScaledHeight() - 166) / 2;
			return new int[] {(left + 7) * scale, (top + 83) * scale, 38 * scale, 18 * scale}; // inventory slots 9 and 10
		});
		for (Armor armor : List.of(IRON, GOLDEN)) {
			PixelImage base = guiShot(context, world, dir, armor, "inventory_" + armor.name() + "_untrimmed", none);
			PixelImage vanilla = guiShot(context, world, dir, armor, "inventory_" + armor.name() + "_vanilla_gold", vanillaGold);
			PixelImage dust = guiShot(context, world, dir, armor, "inventory_" + armor.name() + "_dust_gold", goldDust);
			checkIdentical("inventory " + armor.name(), slots, base, vanilla, dust);
			if (armor == IRON) {
				PixelImage lapis = guiShot(context, world, dir, armor, "inventory_iron_vanilla_lapis", vanillaLapis);
				PixelImage half = guiShot(context, world, dir, armor, "inventory_iron_dust_gold_lapis_50_50", halfDust);
				checkDistinct("inventory iron 50/50", slots, base, vanilla, lapis, half);
			}
		}
		context.setScreen(() -> null);
		notes.add("screenshots in " + dir);
	}

	private PixelImage wornShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, Armor armor, String name,
		Consumer<ItemStack> trim) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			ArmorStand stand = player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(8)).get(0);
			ItemStack chest = new ItemStack(armor.item(EquipmentSlot.CHEST));
			ItemStack legs = new ItemStack(armor.item(EquipmentSlot.LEGS));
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

	private PixelImage guiShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, Armor armor, String name,
		Consumer<ItemStack> trim) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			ItemStack chest = new ItemStack(armor.item(EquipmentSlot.CHEST));
			ItemStack legs = new ItemStack(armor.item(EquipmentSlot.LEGS));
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
			return new PixelImage(image.getWidth(), image.getHeight(), argb);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read screenshot " + file, e);
		}
	}

	private static PixelImage.Diff region(int[] r, PixelImage a, PixelImage b) {
		return PixelImage.compareRegion(a, r[0], r[1], b, r[0], r[1], r[2], r[3]);
	}

	/** Vanilla must differ from untrimmed by at least MIN_BASELINE_DIFF (else nothing was tested); dust must equal vanilla. */
	private void checkIdentical(String what, int[] r, PixelImage untrimmed, PixelImage vanilla, PixelImage dust) {
		PixelImage.Diff baseline = region(r, untrimmed, vanilla);
		if (baseline.mismatches() < MIN_BASELINE_DIFF) {
			failures.add("screenshot " + what + ": vanilla trim changes only " + baseline.mismatches() + " px vs untrimmed (need >= "
				+ MIN_BASELINE_DIFF + ")");
		}
		PixelImage.Diff diff = region(r, vanilla, dust);
		notes.add("screenshot " + what + " vanilla gold vs gold dust: " + diff.describe() + " (trim changes " + baseline.mismatches() + " px)");
		if (!diff.identical()) {
			failures.add("screenshot " + what + " (sentry, vanilla gold vs gold dust): " + diff.describe());
		}
	}

	/** The 50/50 dust must visibly change the untrimmed armor and differ from both pure vanilla trims. */
	private void checkDistinct(String what, int[] r, PixelImage untrimmed, PixelImage gold, PixelImage lapis, PixelImage half) {
		long vsUntrimmed = region(r, untrimmed, half).mismatches();
		long vsGold = region(r, gold, half).mismatches();
		long vsLapis = region(r, lapis, half).mismatches();
		notes.add("screenshot " + what + ": differs from untrimmed by " + vsUntrimmed + " px, gold by " + vsGold + ", lapis by " + vsLapis);
		if (vsUntrimmed < MIN_BASELINE_DIFF || vsGold == 0 || vsLapis == 0) {
			failures.add("screenshot " + what + ": must change the armor (>= " + MIN_BASELINE_DIFF + " px) and differ from both pure trims"
				+ " (untrimmed " + vsUntrimmed + ", gold " + vsGold + ", lapis " + vsLapis + ")");
		}
	}
}
