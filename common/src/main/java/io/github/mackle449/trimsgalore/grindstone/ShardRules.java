package io.github.mackle449.trimsgalore.grindstone;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.io.Reader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;

/**
 * Trimming shards a grindstone gives for one ground trim, from {@code data/trimsgalore/trimsgalore/shards.json}
 * (the highest-priority pack's file wins whole; reloaded with datapacks).
 *
 * Every grind pays {@code base}; styles and glow add nothing (user, 2026-11-24).
 *
 * @param base   any trim (vanilla or ours)
 * @param design extra if the pattern is a custom station design
 * @param template per lone trim template ground (a written one also pays {@code design})
 */
public record ShardRules(int base, int design, int template) {
	private static final Codec<Integer> COUNT = Codec.intRange(0, 64);

	public static final Codec<ShardRules> CODEC = RecordCodecBuilder.create(i -> i.group(
		COUNT.optionalFieldOf("base", 1).forGetter(ShardRules::base),
		COUNT.optionalFieldOf("design", 1).forGetter(ShardRules::design),
		COUNT.optionalFieldOf("template", 1).forGetter(ShardRules::template)
	).apply(i, ShardRules::new));

	private static final Identifier FILE = TrimsGalore.id("trimsgalore/shards.json");
	private static volatile ShardRules current = new ShardRules(1, 1, 1);

	/** The rules the connected server last sent (client side; the defaults until then). */
	private static volatile ShardRules synced = new ShardRules(1, 1, 1);

	public static ShardRules current() {
		return current;
	}

	public static ShardRules synced() {
		return synced;
	}

	public static void setSynced(ShardRules rules) {
		synced = rules;
	}

	/** Shards for grinding the trim off {@code stack}; 0 if it has no trim. A custom design adds {@code design}; a vanilla trim is just {@code base}. */
	public int amount(ItemStack stack) {
		TrimsGaloreTrim ours = stack.get(TrimsGaloreComponents.TRIM.get());
		if (ours == null) {
			return stack.has(DataComponents.TRIM) ? base : 0;
		}
		return base + (ours.pattern() instanceof PatternSource.Design ? design : 0);
	}

	/**
	 * Shards for grinding a lone stack of trim templates: count x template, plus count x design for written ones with
	 * a design. 0 if it is no template or the total is over 64 (one result stack; no clamping).
	 */
	public int templateAmount(ItemStack stack) {
		if (!stack.is(Grinding.TEMPLATES)) {
			return 0;
		}
		boolean written = stack.is(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()) && stack.has(TrimsGaloreComponents.DESIGN.get());
		long total = (long) stack.getCount() * (template + (written ? design : 0));
		return total > 64 ? 0 : (int) total;
	}

	/** Replaces the server rules. Test only (GameTests); restore {@code new ShardRules(1, 1, 1)} after. */
	public static void setCurrentForTest(ShardRules rules) {
		current = rules;
	}

	/** Registers the datapack reload listener that fills {@link #current()}. */
	public static void register() {
		Services.DATA.registerServerReloadListener(TrimsGalore.id("shards"), new Loader());
		Services.NETWORK.registerClientbound(ShardRulesPayload.TYPE, ShardRulesPayload.STREAM_CODEC);
		Services.SERVER_EVENTS.onPlayerJoin(player -> Services.NETWORK.send(player, new ShardRulesPayload(current)));
		Services.SERVER_EVENTS.onDataPackReloadEnd(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				Services.NETWORK.send(player, new ShardRulesPayload(current));
			}
		});
	}

	private static final class Loader extends SimplePreparableReloadListener<ShardRules> {
		@Override
		protected ShardRules prepare(ResourceManager manager, ProfilerFiller profiler) {
			ShardRules rules = new ShardRules(1, 1, 1);
			Resource top = manager.getResource(FILE).orElse(null);
			if (top != null) {
				try (Reader reader = top.openAsReader()) {
					rules = CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(reader)).getOrThrow();
				} catch (Exception e) {
					TrimsGalore.LOGGER.error("Bad {} in pack {}: {}", FILE, top.sourcePackId(), e.toString());
				}
			}
			return rules;
		}

		@Override
		protected void apply(ShardRules rules, ResourceManager manager, ProfilerFiller profiler) {
			current = rules;
		}
	}
}
