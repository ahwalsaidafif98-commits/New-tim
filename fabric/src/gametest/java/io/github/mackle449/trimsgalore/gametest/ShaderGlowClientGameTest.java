package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.IrisCompat;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.client.render.ShaderGlow;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingTrims;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedPipeline;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedRenderer;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.level.block.Blocks;

/**
 * Glowing trims under a shader pack, run alone by {@code ./gradlew runClientGameTest -Pshaders} (Sodium + Iris +
 * Complementary Reimagined). Armor stands at night against a black wall: with shaders off the emissive pass is never
 * submitted and shots with it enabled and disabled are compared; with the pack on, each scene is shot without the pass
 * ("before") and with it ("after", plus stronger values to tune {@link ShaderGlow#STRENGTH}).
 *
 * <p>Styles without glow (Twinkling, Gateway, Echoing mid-bloom, Magmatic, plus an unstyled control) get the same
 * shaders-off checks (nothing submitted, identical shots) and, with the pack on, wide and close shots before and after,
 * each style submitting its own pass; the glowing groups must submit no style's pass on top of glow's.
 *
 * <p>Voided: standard, special, light recolor, armor-anchored and black stands (a black void shows any lighting left
 * in it) are shot with shaders off and with the pack on, where the world route paints its own star textures (two clock times), plus the hand and the
 * inventory. With only the sky drawn (it doesn't move), the shaders-off shot before the pack and the one after it must
 * match (up to a few pixels: where two armor pieces' Voided quads coincide, either may draw first), and nothing may be
 * painted while shaders are off. Each side is shot twice, to tell that noise from a real change. Screenshots go to {@code shader-screenshots/}. Iris is reached by
 * reflection: it is not a compile dependency.
 */
public class ShaderGlowClientGameTest implements FabricClientGameTest {
	/** Set by build.gradle under {@code -Pshaders}: the shader pack zip to load. */
	static final String PACK_PROPERTY = "trimsgalore.shaderpack";

	/**
	 * One armor stand: its trim's material, style (null = none), glow, whether it wears a drawn design, a palette used
	 * instead of the material's (null = the material's) and style params (null = none).
	 */
	private record Look(String name, ResourceKey<TrimMaterial> material, String style, boolean glow, boolean design,
		PaletteSource palette, StyleParams params) {
		private Look(String name, ResourceKey<TrimMaterial> material, String style, boolean glow, boolean design) {
			this(name, material, style, glow, design, null, null);
		}
	}

	/** A pale recolor, so the sky behind the stars (the farthest shade) is light. */
	private static final PaletteSource LIGHT = new PaletteSource.Colors(TrimPalette.of(
		0xFFFFFFFF, 0xFFFFF4D8, 0xFFFFE8C0, 0xFFF8E0C8, 0xFFF0E0E0, 0xFFE8E8F0, 0xFFE0F0F8, 0xFFE8F8FF));

	private static final PaletteSource BLACK = new PaletteSource.Colors(TrimPalette.of(
		0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000));

	/**
	 * The Voided stands, moving or still (for shots compared pixel by pixel): still draws no star layers (first above
	 * last), because {@code star_speed} can't be 0 (the style clamps it to 0.1) and the shader's time can't be pinned.
	 */
	private static List<Look> voided(boolean still) {
		StyleParams plain = still ? params("layer_min", 15, "layer_max", 1) : null;
		StyleParams armor = still ? params("layer_min", 15, "layer_max", 1, "anchor", "armor") : params("anchor", "armor");
		return List.of(
			new Look("voided_standard", TrimMaterials.AMETHYST, "voided", false, false, null, plain),
			new Look("voided_special", TrimMaterials.AMETHYST, "voided", false, false, new PaletteSource.None(), plain),
			new Look("voided_light", TrimMaterials.QUARTZ, "voided", false, false, LIGHT, plain),
			new Look("voided_gold_armor_anchor", TrimMaterials.GOLD, "voided", false, false, null, armor),
			new Look("voided_black", TrimMaterials.QUARTZ, "voided", false, false, BLACK, plain));
	}

	private static StyleParams params(Object... pairs) {
		TreeMap<String, StyleParams.Value> out = new TreeMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			out.put((String) pairs[i], pairs[i + 1] instanceof String t
				? new StyleParams.Value.Text(t) : new StyleParams.Value.Num(((Number) pairs[i + 1]).doubleValue()));
		}
		return new StyleParams(out);
	}

	private static final List<Look> GROUP_A = List.of(
		new Look("diamond_no_glow", TrimMaterials.DIAMOND, null, false, false),
		new Look("diamond_pulsing_glow", TrimMaterials.DIAMOND, "pulsing", true, false),
		new Look("redstone_glow", TrimMaterials.REDSTONE, null, true, false),
		new Look("gold_twinkling_glow", TrimMaterials.GOLD, "twinkling", true, false),
		new Look("emerald_design_glow", TrimMaterials.EMERALD, null, true, true));
	private static final List<Look> GROUP_B = List.of(
		new Look("gold_magmatic_glow", TrimMaterials.GOLD, "magmatic", true, false),
		new Look("amethyst_gateway_glow", TrimMaterials.AMETHYST, "gateway", true, false),
		new Look("emerald_slime_glow", TrimMaterials.EMERALD, "slime", true, false),
		new Look("lapis_echoing_glow", TrimMaterials.LAPIS, "echoing", true, false),
		new Look("amethyst_voided_glow", TrimMaterials.AMETHYST, "voided", true, false));

	/** The styles that bloom under a pack without the glow flag, and an unstyled control. */
	private static final List<Look> STYLES = List.of(
		new Look("twinkling", TrimMaterials.EMERALD, "twinkling", false, false),
		new Look("gateway", TrimMaterials.AMETHYST, "gateway", false, false),
		new Look("echoing", TrimMaterials.DIAMOND, "echoing", false, false),
		new Look("magmatic", TrimMaterials.GOLD, "magmatic", false, false),
		new Look("plain_control", TrimMaterials.REDSTONE, null, false, false));
	private static final int ECHOING_STAND = 2;
	/** The style clock for the style shots. */
	private static final double STYLE_TIME = 200.0;
	/** The passes only a style without glow submits. */
	private static final List<ShaderGlow.Part> STYLE_PARTS =
		List.of(ShaderGlow.Part.SPARKLES, ShaderGlow.Part.HOT_SPOTS, ShaderGlow.Part.BLOOMS);

	/** The shaders-off Voided shots match if at most this many pixels differ, by at most this much per channel. */
	private static final int NOISE_PIXELS = 32;
	private static final int NOISE_DELTA = 16;
	/**
	 * Shaders-off style shots may differ by this much per channel anywhere: Gateway draws at block light 11, which
	 * vanilla's lightmap flickers at random every tick.
	 */
	private static final int FLICKER_DELTA = 1;

	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			try {
				run(context, world);
			} finally {
				StyleRenderer.overrideClock(null);
				ShaderGlow.overrideStrength(null);
				context.runOnClient(mc -> {
					EchoingTrims.blooms().clear();
					setShaders(false);
					CustomTrimTextures.cache().clear();
				});
			}
		}
		String report = String.join("; ", notes);
		System.out.println("[ShaderGlow] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Shader glow check FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("shader-screenshots");
		context.getInput().resizeWindow(1600, 900);
		context.runOnClient(mc -> {
			mc.options.cloudStatus().set(CloudStatus.OFF);
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});
		world.getServer().runCommand("time set midnight");
		world.getServer().runCommand("weather clear");
		world.getServer().runCommand("gamemode spectator @p");
		BlockPos origin = world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			BlockPos at = BlockPos.containing(player.getX(), player.getY(), player.getZ());
			for (int x = -9; x <= 9; x++) {
				for (int y = 0; y <= 5; y++) {
					player.level().setBlockAndUpdate(at.offset(x, y, 5), Blocks.CONCRETE.black().defaultBlockState());
				}
				for (int z = -1; z <= 4; z++) {
					player.level().setBlockAndUpdate(at.offset(x, -1, z), Blocks.CONCRETE.black().defaultBlockState());
				}
			}
			for (int i = 0; i < GROUP_A.size(); i++) {
				ArmorStand stand = new ArmorStand(player.level(), at.getX() + 0.5 + standX(i), at.getY(), at.getZ() + 3.5);
				stand.setNoGravity(true);
				stand.setYRot(180f);
				stand.addTag("shader_glow_" + i);
				player.level().addFreshEntity(stand);
			}
			return at;
		});
		StyleRenderer.overrideClock(10.0);

		// ---- shaders off (Iris loaded, no pack): the pass must never be submitted ----
		wideCamera(world, origin);
		equip(world, GROUP_A);
		context.waitTicks(100);
		check(context.computeOnClient(mc -> IrisCompat.state()) == IrisCompat.State.NO_PACK, "expected Iris with no pack at start");
		long before = ShaderGlow.submitted();
		PixelImage offEnabled = shot(context, dir, "off_groupA_pass_enabled");
		ShaderGlow.overrideStrength(0f);
		context.waitTicks(10);
		PixelImage offDisabled = shot(context, dir, "off_groupA_pass_disabled");
		ShaderGlow.overrideStrength(null);
		check(ShaderGlow.submitted() == before, "the pass was submitted with shaders off");
		notes.add("shaders off: " + (ShaderGlow.submitted() - before) + " passes submitted; enabled vs disabled on the stands: "
			+ stands(offDisabled, offEnabled).describe());
		long stylesStart = ShaderGlow.submitted();
		styleScene(context, world, origin);
		PixelImage stylesEnabled = shot(context, dir, "off_styles_pass_enabled");
		ShaderGlow.overrideStrength(0f);
		context.waitTicks(10);
		PixelImage stylesDisabled = shot(context, dir, "off_styles_pass_disabled");
		ShaderGlow.overrideStrength(null);
		check(ShaderGlow.submitted() == stylesStart, "a style pass was submitted with shaders off");
		checkSame(stylesDisabled, stylesEnabled, "styles, shaders off, pass disabled vs enabled");
		StyleRenderer.overrideClock(10.0);
		long paintsAtStart = VoidedRenderer.projectedPaints();
		voidedShots(context, world, dir, origin, "off");
		PixelImage voidedStill = stillShot(context, world, dir, origin, "off_voided_still");
		PixelImage voidedStillRepeat = stillShot(context, world, dir, origin, "off_voided_still_repeat");
		notes.add("Voided, two shaders-off shots before the pack: " + differences(voidedStill, voidedStillRepeat));
		check(VoidedRenderer.projectedPaints() == paintsAtStart, "Voided painted a star texture with shaders off");

		// ---- pack on ----
		installPack(context);
		context.runOnClient(mc -> setShaders(true));
		context.waitTicks(200);
		boolean packOn = context.computeOnClient(mc -> IrisCompat.state() == IrisCompat.State.PACK);
		check(packOn, "the shader pack is not in use after enabling it (see the log)");
		if (packOn) {
			for (int group = 0; group < 2; group++) {
				String name = group == 0 ? "groupA" : "groupB";
				equip(world, group == 0 ? GROUP_A : GROUP_B);
				wideCamera(world, origin);
				context.waitTicks(40);
				List<Long> styleParts = counts(STYLE_PARTS);
				packShot(context, dir, "pack_" + name + "_before", 0f);
				long submitted = ShaderGlow.submitted();
				packShot(context, dir, "pack_" + name + "_after", null);
				check(ShaderGlow.submitted() > submitted, name + ": no emissive pass was submitted with the pack on");
				packShot(context, dir, "pack_" + name + "_strength100", 1f);
				check(counts(STYLE_PARTS).equals(styleParts), name + ": a glowing trim took a style pass on top of glow's");
			}
			stylePackShots(context, world, dir, origin);
			StyleRenderer.overrideClock(10.0);
			equip(world, GROUP_A);
			closeCamera(world, origin, 1);
			context.waitTicks(40);
			packShot(context, dir, "pack_pulsing_before", 0f);
			packShot(context, dir, "pack_pulsing_after", null);
			packShot(context, dir, "pack_pulsing_strength070", 0.7f);
			packShot(context, dir, "pack_pulsing_strength100", 1f);
			ShaderGlow.overrideStrength(null);

			// ---- Voided: the projected route in the world, the real shader in the GUI ----
			long paints = VoidedRenderer.projectedPaints();
			voidedShots(context, world, dir, origin, "pack");
			check(VoidedRenderer.projectedPaints() > paints, "no Voided star texture was painted with the pack on");
			check(context.computeOnClient(mc -> VoidedPipeline.ensureCompiled()), "the Voided pipeline did not compile with the pack on");
			// Smoothness evidence (a note, not a check): moving stands shot back to back; stars drawn every frame from the
			// sub-tick clock differ even when no game tick passed between the two.
			equip(world, voided(false));
			wideCamera(world, origin);
			context.waitTicks(40);
			long tickA = context.computeOnClient(mc -> mc.level.getGameTime());
			PixelImage frameA = shot(context, dir, "pack_voided_frame_a");
			PixelImage frameB = shot(context, dir, "pack_voided_frame_b");
			long tickB = context.computeOnClient(mc -> mc.level.getGameTime());
			notes.add("Voided pack, back-to-back shots (game tick " + tickA + " to " + tickB + "): " + differences(frameA, frameB));
			stillShot(context, world, dir, origin, "pack_voided_still");
			handAndInventory(context, world, dir, origin);
		}

		// ---- shaders off again ----
		ShaderGlow.overrideStrength(null);
		context.runOnClient(mc -> setShaders(false));
		long paintsOff = VoidedRenderer.projectedPaints();
		PixelImage voidedStillAgain = stillShot(context, world, dir, origin, "off_again_voided_still");
		PixelImage voidedStillAgainRepeat = stillShot(context, world, dir, origin, "off_again_voided_still_repeat");
		PixelImage.Diff voidedDiff = stands(voidedStill, voidedStillAgain);
		check(voidedDiff.mismatches() <= NOISE_PIXELS && voidedDiff.maxChannelDelta() <= NOISE_DELTA,
			"Voided with shaders off differs after using the pack: " + voidedDiff.describe());
		check(VoidedRenderer.projectedPaints() == paintsOff, "Voided painted a star texture after shaders were switched off");
		notes.add("Voided, shaders off before vs after the pack: " + differences(voidedStill, voidedStillAgain));
		notes.add("Voided, two shaders-off shots after the pack: " + differences(voidedStillAgain, voidedStillAgainRepeat));
		wideCamera(world, origin);
		equip(world, GROUP_A);
		context.waitTicks(100);
		long after = ShaderGlow.submitted();
		PixelImage offAgain = shot(context, dir, "off_again_groupA");
		check(ShaderGlow.submitted() == after, "the pass was submitted after shaders were switched off");
		notes.add("shaders off again vs first off shot on the stands: " + stands(offEnabled, offAgain).describe());
		styleScene(context, world, origin);
		PixelImage stylesAgain = shot(context, dir, "off_again_styles");
		check(ShaderGlow.submitted() == after, "a style pass was submitted after shaders were switched off");
		checkSame(stylesEnabled, stylesAgain, "styles, shaders off before vs after the pack");
		notes.add("screenshots in " + dir);
	}

	/**
	 * The style stands at {@link #STYLE_TIME}, wide: the Echoing one with a hit and an attack bloom mid-spread (added
	 * after the equip sounds; the attack's rest time keeps later sounds out).
	 */
	private static void styleScene(ClientGameTestContext context, TestSingleplayerContext world, BlockPos origin) {
		equip(world, STYLES);
		world.getServer().runCommand("time set midnight");
		wideCamera(world, origin);
		StyleRenderer.overrideClock(STYLE_TIME);
		context.waitTicks(100);
		int echoing = world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			return player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(12),
				stand -> stand.entityTags().contains("shader_glow_" + ECHOING_STAND)).get(0).getId();
		});
		context.runOnClient(mc -> {
			EchoingTrims.blooms().clear();
			EchoingTrims.blooms().hit(echoing, STYLE_TIME - 24, 24, 25);
			EchoingTrims.blooms().attack(echoing, STYLE_TIME - 8);
		});
		context.waitTicks(5);
	}

	/** Pack on: the style stands without the passes and with them, wide and then each style close up. */
	private void stylePackShots(ClientGameTestContext context, TestSingleplayerContext world, Path dir, BlockPos origin) {
		styleScene(context, world, origin);
		context.waitTicks(40);
		long none = ShaderGlow.submitted();
		packShot(context, dir, "pack_styles_before", 0f);
		check(ShaderGlow.submitted() == none, "a pass was submitted at strength 0");
		List<ShaderGlow.Part> parts = List.of(ShaderGlow.Part.SPARKLES, ShaderGlow.Part.TRIM, ShaderGlow.Part.BLOOMS,
			ShaderGlow.Part.HOT_SPOTS);
		List<Long> start = counts(parts);
		packShot(context, dir, "pack_styles_after", null);
		List<Long> end = counts(parts);
		for (int i = 0; i < parts.size(); i++) {
			check(end.get(i) > start.get(i), STYLES.get(i).name() + ": no " + parts.get(i) + " pass was submitted with the pack on");
		}
		for (int i = 0; i < parts.size(); i++) {
			closeCamera(world, origin, i);
			context.waitTicks(30);
			packShot(context, dir, "pack_style_" + STYLES.get(i).name() + "_before", 0f);
			packShot(context, dir, "pack_style_" + STYLES.get(i).name() + "_after", null);
		}
		ShaderGlow.overrideStrength(null);
	}

	private static List<Long> counts(List<ShaderGlow.Part> parts) {
		return parts.stream().map(ShaderGlow::submitted).toList();
	}

	/** Two shaders-off shots that must show the same stands. */
	private void checkSame(PixelImage a, PixelImage b, String what) {
		PixelImage.Diff diff = stands(a, b);
		check(diff.maxChannelDelta() <= FLICKER_DELTA, what + " differ: " + diff.describe());
		notes.add(what + ": " + diff.describe());
	}

	/** The moving Voided stands at two clock times (wide), then close-ups of the special and the light one. */
	private static void voidedShots(ClientGameTestContext context, TestSingleplayerContext world, Path dir, BlockPos origin,
		String prefix) {
		equip(world, voided(false));
		world.getServer().runCommand("time set midnight");
		wideCamera(world, origin);
		StyleRenderer.overrideClock(10.0);
		context.waitTicks(100);
		shot(context, dir, prefix + "_voided_t0");
		StyleRenderer.overrideClock(4010.0);
		context.waitTicks(40);
		shot(context, dir, prefix + "_voided_t1");
		StyleRenderer.overrideClock(10.0);
		for (int stand : new int[] {1, 2}) {
			closeCamera(world, origin, stand);
			context.waitTicks(40);
			shot(context, dir, prefix + "_voided_close_" + voided(false).get(stand).name());
		}
	}

	/** The wide shot of the still Voided stands, at the same time of night each time. */
	private static PixelImage stillShot(ClientGameTestContext context, TestSingleplayerContext world, Path dir, BlockPos origin,
		String name) {
		equip(world, voided(true));
		world.getServer().runCommand("time set midnight");
		wideCamera(world, origin);
		StyleRenderer.overrideClock(10.0);
		context.waitTicks(120);
		world.getServer().runCommand("time set midnight");
		context.waitTicks(5);
		return shot(context, dir, name);
	}

	/** A special Voided chestplate in the first-person hand (world route) and in the inventory (GUI route), pack on. */
	private static void handAndInventory(ClientGameTestContext context, TestSingleplayerContext world, Path dir, BlockPos origin) {
		world.getServer().runCommand("gamemode creative @p");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			var voided = server.registryAccess().lookupOrThrow(TrimStyle.KEY)
				.getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id("voided")));
			var silence = server.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SILENCE);
			ItemStack chestplate = new ItemStack(Items.IRON_CHESTPLATE);
			chestplate.set(TrimsGaloreComponents.TRIM.get(),
				new TrimsGaloreTrim(silence, new PaletteSource.None(), Optional.of(voided)));
			player.getInventory().setSelectedSlot(0);
			player.getInventory().setItem(0, chestplate.copy());
			player.getInventory().setItem(9, chestplate.copy());
			player.setItemSlot(EquipmentSlot.CHEST, chestplate.copy());
		});
		wideCamera(world, origin);
		context.runOnClient(mc -> mc.gui.hud.toggle());
		context.waitTicks(40);
		shot(context, dir, "pack_voided_hand");
		context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(20);
		shot(context, dir, "pack_voided_inventory");
		context.setScreen(() -> null);
		context.runOnClient(mc -> mc.gui.hud.toggle());
		world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().get(0).getInventory().clearContent());
		world.getServer().runCommand("gamemode spectator @p");
	}

	private void check(boolean ok, String failure) {
		if (!ok) {
			failures.add(failure);
		}
	}

	/** Stand {@code i}'s offset: the first of a group on the screen's left (the camera looks toward +z). */
	private static double standX(int i) {
		return 2.6 - 1.3 * i;
	}

	private static void wideCamera(TestSingleplayerContext world, BlockPos origin) {
		camera(world, origin.getX() + 0.5, origin.getY() + 0.1, origin.getZ() + 0.2, 10f);
	}

	private static void closeCamera(TestSingleplayerContext world, BlockPos origin, int stand) {
		camera(world, origin.getX() + 0.5 + standX(stand), origin.getY() - 0.1, origin.getZ() + 1.7, 14f);
	}

	private static void camera(TestSingleplayerContext world, double x, double y, double z, float pitch) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			player.teleportTo(player.level(), x, y, z, Set.of(), 0f, pitch, false);
		});
	}

	private static void equip(TestSingleplayerContext world, List<Look> looks) {
		TrimDesign design = DesignClientGameTest.design(false);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			var registries = server.registryAccess();
			var silence = registries.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SILENCE);
			for (ArmorStand stand : player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(12))) {
				for (int i = 0; i < looks.size(); i++) {
					if (!stand.entityTags().contains("shader_glow_" + i)) {
						continue;
					}
					Look look = looks.get(i);
					var material = registries.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(look.material()).value();
					var style = Optional.ofNullable(look.style()).map(s -> (net.minecraft.core.Holder<TrimStyle>) registries
						.lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(s))));
					for (EquipmentSlot slot : SLOTS) {
						ItemStack stack = new ItemStack(switch (slot) {
							case HEAD -> Items.IRON_HELMET;
							case CHEST -> Items.IRON_CHESTPLATE;
							case LEGS -> Items.IRON_LEGGINGS;
							default -> Items.IRON_BOOTS;
						});
						PatternSource pattern = look.design()
							? new PatternSource.Design(design.partFor(slot).orElseThrow()) : new PatternSource.Vanilla(silence);
						PaletteSource palette = look.palette() != null ? look.palette() : new PaletteSource.Ref(material.paletteId());
						stack.set(TrimsGaloreComponents.TRIM.get(),
							new TrimsGaloreTrim(pattern, palette, style, look.glow(), Optional.ofNullable(look.params())));
						stand.setItemSlot(slot, stack);
					}
				}
			}
		});
	}

	static void installPack(ClientGameTestContext context) {
		Path source = Path.of(System.getProperty(PACK_PROPERTY));
		context.runOnClient(mc -> {
			try {
				Path target = FabricLoader.getInstance().getGameDir().resolve("shaderpacks").resolve(source.getFileName());
				Files.createDirectories(target.getParent());
				Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
				Object config = Class.forName("net.irisshaders.iris.Iris").getMethod("getIrisConfig").invoke(null);
				config.getClass().getMethod("setShaderPackName", String.class).invoke(config, target.getFileName().toString());
			} catch (IOException | ReflectiveOperationException e) {
				throw new IllegalStateException("Cannot install the shader pack " + source, e);
			}
		});
	}

	/** Iris's public API: switches shaders on or off and reloads. Render thread. */
	static void setShaders(boolean on) {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object config = api.getMethod("getConfig").invoke(api.getMethod("getInstance").invoke(null));
			Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig")
				.getMethod("setShadersEnabledAndApply", boolean.class).invoke(config, on);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Cannot switch shaders", e);
		}
	}

	/** A shot at a pass strength (0 = no pass, null = the shipped one), after the pack's temporal filters settle. */
	private static void packShot(ClientGameTestContext context, Path dir, String name, Float strength) {
		ShaderGlow.overrideStrength(strength);
		context.waitTicks(30);
		shot(context, dir, name);
	}

	/** The middle of the screen, where the stands are. */
	private static PixelImage.Diff stands(PixelImage a, PixelImage b) {
		int x = a.width() * 5 / 100;
		int y = a.height() * 30 / 100;
		return PixelImage.compareRegion(a, x, y, b, x, y, a.width() * 90 / 100, a.height() * 55 / 100);
	}

	/** {@link #stands} described, with the screenshot coordinates of the first differing pixels. */
	private static String differences(PixelImage a, PixelImage b) {
		List<String> at = new ArrayList<>();
		for (int y = 0; y < a.height() && at.size() < NOISE_PIXELS; y++) {
			for (int x = 0; x < a.width() && at.size() < NOISE_PIXELS; x++) {
				if (a.get(x, y) != b.get(x, y)) {
					at.add(x + "," + y);
				}
			}
		}
		return stands(a, b).describe() + "; whole frame differs at " + at;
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
}
