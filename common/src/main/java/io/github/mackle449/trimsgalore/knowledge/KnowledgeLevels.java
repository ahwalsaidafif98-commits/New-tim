package io.github.mackle449.trimsgalore.knowledge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.platform.Services;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * The knowledge level each gated thing needs, from {@code data/trimsgalore/trimsgalore/knowledge_levels.json}
 * (merged across packs, later packs win per key; reloaded with datapacks). A missing entry is level 0 (ungated).
 * Recipes have no levels (user, 2026-11-28); an older file's {@code recipes} map is ignored.
 *
 * @param styles    one level at which every trim style unlocks together ("styled dust"); the old per-style map is no longer read
 * @param glow      level for glow dust
 * @param special level for special (stylish gem) dust
 * @param features  block or feature id (e.g. {@code trimsgalore:trimming_station}) -> level
 */
public record KnowledgeLevels(Optional<Integer> styles,
		Optional<Integer> glow, Optional<Integer> special, Map<Identifier, Integer> features) {
	/** The name the special level had before the rename; still accepted when reading. */
	public static final String LEGACY_UNCOLORED = "uncolored";
	private static final Codec<Integer> LEVEL = Codec.intRange(0, 1000);
	private static final Codec<Map<Identifier, Integer>> LEVELS = Codec.unboundedMap(Identifier.CODEC, LEVEL);

	public static final Codec<KnowledgeLevels> CODEC = RecordCodecBuilder.create(i -> i.group(
		LEVEL.optionalFieldOf("styles").forGetter(KnowledgeLevels::styles),
		LEVEL.optionalFieldOf("glow").forGetter(KnowledgeLevels::glow),
		LEVEL.optionalFieldOf("special").forGetter(KnowledgeLevels::special),
		LEVEL.optionalFieldOf(LEGACY_UNCOLORED).forGetter(l -> Optional.empty()), // read only; never written
		LEVELS.optionalFieldOf("features", Map.of()).forGetter(KnowledgeLevels::features)
	).apply(i, (styles, glow, special, legacy, features) ->
		new KnowledgeLevels(styles, glow, special.or(() -> legacy), features)));

	public static final KnowledgeLevels EMPTY = new KnowledgeLevels(Optional.empty(), Optional.empty(), Optional.empty(), Map.of());

	private static final Identifier FILE = TrimsGalore.id("trimsgalore/knowledge_levels.json");
	private static volatile KnowledgeLevels current = EMPTY;

	/** The levels the connected server last sent (client side; what the journal screen shows). */
	private static volatile KnowledgeLevels synced = EMPTY;

	public static KnowledgeLevels current() {
		return current;
	}

	public static KnowledgeLevels synced() {
		return synced;
	}

	public static void setSynced(KnowledgeLevels levels) {
		synced = levels;
	}

	/** The level every trim style needs (they unlock as one group). */
	public int styleLevel() {
		return styles.orElse(0);
	}

	public int glowLevel() {
		return glow.orElse(0);
	}

	public int specialLevel() {
		return special.orElse(0);
	}

	public int feature(Identifier id) {
		return features.getOrDefault(id, 0);
	}

	/** This with {@code higher}'s entries taking priority (a pack loaded later). */
	public KnowledgeLevels overlay(KnowledgeLevels higher) {
		return new KnowledgeLevels(higher.styles.isPresent() ? higher.styles : styles,
			higher.glow.isPresent() ? higher.glow : glow, higher.special.isPresent() ? higher.special : special,
			merge(features, higher.features));
	}

	private static Map<Identifier, Integer> merge(Map<Identifier, Integer> low, Map<Identifier, Integer> high) {
		Map<Identifier, Integer> out = new HashMap<>(low);
		out.putAll(high);
		return Map.copyOf(out);
	}

	/** Registers the datapack reload listener that fills {@link #current()}. */
	public static void register() {
		Services.DATA.registerServerReloadListener(TrimsGalore.id("knowledge_levels"), new Loader());
	}

	private static final class Loader extends SimplePreparableReloadListener<KnowledgeLevels> {
		@Override
		protected KnowledgeLevels prepare(ResourceManager manager, ProfilerFiller profiler) {
			KnowledgeLevels merged = EMPTY;
			for (Resource resource : manager.getResourceStack(FILE)) { // lowest priority first
				try (Reader reader = resource.openAsReader()) {
					merged = merged.overlay(CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(reader)).getOrThrow());
				} catch (Exception e) {
					TrimsGalore.LOGGER.error("Bad {} in pack {}: {}", FILE, resource.sourcePackId(), e.toString());
				}
			}
			return merged;
		}

		@Override
		protected void apply(KnowledgeLevels levels, ResourceManager manager, ProfilerFiller profiler) {
			current = levels;
		}
	}
}
