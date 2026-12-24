package io.github.mackle449.trimsgalore.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.mortar.Mortars;
import io.github.mackle449.trimsgalore.station.TrimmingStations;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import io.github.mackle449.trimsgalore.tuner.DustTuners;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Dev only: {@code /trimsgalore dev_scene} builds the loader match scene at the executor's block (the origin), the same on
 * every loader: 9 armor stands in full diamond armor facing south (untrimmed, vanilla Silence/iron, then the gallery's 7
 * looks as dust trims), 8 item frames on the floor (a plain dust, then one dust per look), and the mortar, trimming
 * station and dust tuner. With the literal {@code shaders} it adds 3 more stands continuing the first row (x 18.5, 20.5,
 * 22.5): Glow, Voided special and Voided armor-anchored, for shader pack shots. Noon, clear. Offsets below are from the origin; {@code DevSceneCapture} poses its camera on them.
 */
public final class DevSceneCommand {
	/** Cleared area: x -2..23, y 0..5, z 0..7, on a stone floor at y -1. */
	private static final int MIN_X = -2, MAX_X = 23, HEIGHT = 6, MAX_Z = 7;
	/** Stand {@code i} at x 2i, this z. */
	public static final int STANDS_Z = 2;
	/** Frame {@code i} at x FRAMES_X + i, this z, on the floor. */
	public static final int FRAMES_X = 4, FRAMES_Z = 5;
	public static final BlockPos MORTAR = new BlockPos(13, 0, 5);
	public static final BlockPos STATION = new BlockPos(15, 0, 5);
	public static final BlockPos TUNER = new BlockPos(17, 0, 5);

	private record Look(String style, ResourceKey<TrimMaterial> material) {
	}

	/** {@code GalleryClientGameTest}'s looks. */
	private static final List<Look> LOOKS = List.of(
		new Look("slime", TrimMaterials.EMERALD),
		new Look("pulsing", TrimMaterials.GOLD),
		new Look("twinkling", TrimMaterials.LAPIS),
		new Look("magmatic", TrimMaterials.REDSTONE),
		new Look("echoing", TrimMaterials.AMETHYST),
		new Look("gateway", TrimMaterials.DIAMOND),
		new Look("voided", TrimMaterials.DIAMOND));

	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final Item[] DIAMOND = {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS};

	private DevSceneCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> node() {
		return Commands.literal("dev_scene").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> build(c.getSource(), false))
			.then(Commands.literal("shaders").executes(c -> build(c.getSource(), true)));
	}

	private static int build(CommandSourceStack source, boolean shaders) {
		ServerLevel level = source.getLevel();
		BlockPos origin = BlockPos.containing(source.getPosition());
		AABB area = AABB.encapsulatingFullBlocks(origin.offset(MIN_X, -1, 0), origin.offset(MAX_X, HEIGHT, MAX_Z));
		level.getEntitiesOfClass(Entity.class, area, e -> e instanceof ArmorStand || e instanceof ItemFrame).forEach(Entity::discard);
		for (BlockPos pos : BlockPos.betweenClosed(origin.offset(MIN_X, -1, 0), origin.offset(MAX_X, HEIGHT - 1, MAX_Z))) {
			level.setBlock(pos, (pos.getY() < origin.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		Holder<TrimPattern> silence = level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SILENCE);
		for (int i = 0; i < 2 + LOOKS.size(); i++) {
			ArmorStand stand = new ArmorStand(level, origin.getX() + 2 * i + 0.5, origin.getY(), origin.getZ() + STANDS_Z + 0.5);
			stand.setNoGravity(true);
			for (int s = 0; s < SLOTS.length; s++) {
				ItemStack armor = new ItemStack(DIAMOND[s]);
				if (i == 1) {
					armor.set(DataComponents.TRIM, new ArmorTrim(
						level.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.IRON), silence));
				} else if (i > 1) {
					Look look = LOOKS.get(i - 2);
					armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(silence,
						new PaletteSource.Blend(DustComposition.of(look.material())), Optional.of(style(level, look))));
				}
				stand.setItemSlot(SLOTS[s], armor);
			}
			level.addFreshEntity(stand);
		}
		if (shaders) {
			addShaderStands(level, origin, silence);
		}
		for (int i = 0; i < 1 + LOOKS.size(); i++) {
			ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
			if (i > 0) {
				Look look = LOOKS.get(i - 1);
				dust.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(look.material()));
				dust.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(Optional.of(style(level, look)), false));
			}
			ItemFrame frame = new ItemFrame(level, origin.offset(FRAMES_X + i, 0, FRAMES_Z), Direction.UP);
			frame.setItem(dust, false);
			level.addFreshEntity(frame);
		}
		level.setBlock(origin.offset(MORTAR), Mortars.BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(origin.offset(STATION), TrimmingStations.BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(origin.offset(TUNER), DustTuners.BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
		CommandSourceStack quiet = source.withSuppressedOutput();
		source.getServer().getCommands().performPrefixedCommand(quiet, "time set 6000");
		source.getServer().getCommands().performPrefixedCommand(quiet, "weather clear");
		// The station and tuner are knowledge-gated; the scene opens both.
		if (source.getPlayer() != null) {
			Knowledge.setLevel(source.getPlayer(), 100);
		}
		source.sendSuccess(() -> Component.literal("Built the dev scene"), false);
		return 1;
	}

	private static Holder<TrimStyle> style(ServerLevel level, Look look) {
		return style(level, look.style());
	}

	private static Holder<TrimStyle> style(ServerLevel level, String id) {
		return level.registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(id)));
	}

	/** {@code ShaderGlowClientGameTest}'s glow, voided_special and voided_armor_anchor looks, on diamond armor. */
	private static void addShaderStands(ServerLevel level, BlockPos origin, Holder<TrimPattern> silence) {
		PaletteSource gold = new PaletteSource.Blend(DustComposition.of(TrimMaterials.GOLD));
		StyleParams anchor = new StyleParams(new TreeMap<>(Map.of("anchor", new StyleParams.Value.Text("armor"))));
		Holder<TrimStyle> voided = style(level, "voided");
		TrimsGaloreTrim[] trims = {
			new TrimsGaloreTrim(new PatternSource.Vanilla(silence), gold, Optional.empty(), true, Optional.empty()),
			new TrimsGaloreTrim(new PatternSource.Vanilla(silence), new PaletteSource.None(), Optional.of(voided), false, Optional.empty()),
			new TrimsGaloreTrim(new PatternSource.Vanilla(silence), gold, Optional.of(voided), false, Optional.of(anchor))};
		for (int i = 0; i < trims.length; i++) {
			ArmorStand stand = new ArmorStand(level, origin.getX() + 18.5 + 2 * i, origin.getY(), origin.getZ() + STANDS_Z + 0.5);
			stand.setNoGravity(true);
			for (int s = 0; s < SLOTS.length; s++) {
				ItemStack armor = new ItemStack(DIAMOND[s]);
				armor.set(TrimsGaloreComponents.TRIM.get(), trims[i]);
				stand.setItemSlot(SLOTS[s], armor);
			}
			level.addFreshEntity(stand);
		}
	}
}
