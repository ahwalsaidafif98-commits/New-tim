package io.github.mackle449.trimsgalore.loot;

import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.platform.Services;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.storage.loot.LootPool;

/**
 * Trimmed gear in vanilla chests (no mixin; the loader's loot-table event,
 * via {@code DataHooks.modifyLootTables}, adds pools that nest our own tables, so packs edit or empty those):
 * <ul>
 * <li>user, 2026-11-22: ~20% trimmed low-tier armor ({@code trimsgalore:chests/trimmed_armor}; {@code trimsgalore:random_trim} rolls the trim) in {@link #CHESTS};</li>
 * <li>user, 2026-11-23: ~15% 1-3 trim shards ({@code trimsgalore:chests/trim_shards}) in the same chests;</li>
 * <li>user, 2026-11-23: ~3% one stylish gem ({@code trimsgalore:chests/stylish_gem}) in the rare chests {@link #RARE_CHESTS}.</li>
 * </ul>
 * Each pool is decoded from JSON so the nested reference stays a lazy table key. Tables another mod replaced
 * are skipped by the loader hook; vanilla's feature packs are kept (see {@code FabricDataHooks}).
 */
public final class TrimmedLoot {
	/** One roll of {@code table} against nothing: {@code weight} of {@code weight + empty}. */
	private static String pool(String table, int weight, int empty) {
		return "{\"rolls\": 1, \"entries\": ["
			+ "{\"type\": \"minecraft:loot_table\", \"value\": \"" + table + "\", \"weight\": " + weight + "},"
			+ "{\"type\": \"minecraft:empty\", \"weight\": " + empty + "}]}";
	}

	/** 20%: weight 1 against 4. */
	private static final String ARMOR_POOL = pool("trimsgalore:chests/trimmed_armor", 1, 4);
	/** 15%: weight 3 against 17. */
	private static final String SHARDS_POOL = pool("trimsgalore:chests/trim_shards", 3, 17);
	/** 3%: weight 3 against 97. */
	private static final String GEM_POOL = pool("trimsgalore:chests/stylish_gem", 3, 97);

	public static final Set<Identifier> CHESTS = Set.of(
		vanilla("chests/village/village_armorer"), vanilla("chests/village/village_butcher"),
		vanilla("chests/village/village_cartographer"), vanilla("chests/village/village_desert_house"),
		vanilla("chests/village/village_fisher"), vanilla("chests/village/village_fletcher"),
		vanilla("chests/village/village_mason"), vanilla("chests/village/village_plains_house"),
		vanilla("chests/village/village_savanna_house"), vanilla("chests/village/village_shepherd"),
		vanilla("chests/village/village_snowy_house"), vanilla("chests/village/village_taiga_house"),
		vanilla("chests/village/village_tannery"), vanilla("chests/village/village_temple"),
		vanilla("chests/village/village_toolsmith"), vanilla("chests/village/village_weaponsmith"),
		vanilla("chests/simple_dungeon"), vanilla("chests/abandoned_mineshaft"), vanilla("chests/ruined_portal"),
		vanilla("chests/shipwreck_supply"), vanilla("chests/shipwreck_treasure"), vanilla("chests/desert_pyramid"),
		vanilla("chests/jungle_temple"), vanilla("chests/pillager_outpost"));

	/** Rare chests (and trial vaults' rare reward tables) that may hold a stylish gem. */
	public static final Set<Identifier> RARE_CHESTS = Set.of(
		vanilla("chests/ancient_city"), vanilla("chests/end_city_treasure"), vanilla("chests/bastion_treasure"),
		vanilla("chests/trial_chambers/reward_rare"), vanilla("chests/trial_chambers/reward_ominous_rare"));

	private TrimmedLoot() {
	}

	private static Identifier vanilla(String path) {
		return Identifier.withDefaultNamespace(path);
	}

	public static void register() {
		RandomTrimFunction.register();
		Services.DATA.modifyLootTables((key, addPool, registries) -> {
			var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
			if (CHESTS.contains(key.identifier())) {
				add(addPool, ops, ARMOR_POOL);
				add(addPool, ops, SHARDS_POOL);
			}
			if (RARE_CHESTS.contains(key.identifier())) {
				add(addPool, ops, GEM_POOL);
			}
		});
	}

	private static void add(Consumer<LootPool> addPool, RegistryOps<com.google.gson.JsonElement> ops, String pool) {
		LootPool.CODEC.parse(ops, GsonHelper.parse(pool))
			.resultOrPartial(error -> TrimsGalore.LOGGER.error("Trimmed loot pool: {}", error))
			.ifPresent(addPool);
	}
}
