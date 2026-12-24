package io.github.mackle449.trimsgalore.tuner;

import io.github.mackle449.trimsgalore.EasierRecipes;
import io.github.mackle449.trimsgalore.TrimsGaloreSounds;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeGate;
import io.github.mackle449.trimsgalore.pricing.DustBill;
import io.github.mackle449.trimsgalore.pricing.DustDesign;
import io.github.mackle449.trimsgalore.pricing.DustPricing;
import io.github.mackle449.trimsgalore.pricing.DustTuning;
import io.github.mackle449.trimsgalore.pricing.PigmentTable;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimStyles;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TunedDust;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The server side of the Dust Tuner: Craft and Modify. The client sends only the design (shades, style, glow,
 * params) and a count; the server prices it again with {@link DustPricing} (any price the client shows is ignored),
 * takes exactly the bill from the tuner's ingredient slots (extras stay) and writes the result. Each action returns
 * {@link Result}; failures change nothing. Packets go through {@link #handle}, which adds a short per-player cooldown.
 */
public final class DustTuner {
	/** Ticks between two accepted tuner actions of one player (spam guard; the plan: about one per second). */
	public static final int COOLDOWN_TICKS = 10;
	private static final Map<UUID, Long> LAST_ACTION = new ConcurrentHashMap<>();

	private DustTuner() {
	}

	/** An action's outcome: ok, or why not (a lang key under {@code screen.trimsgalore.tuner.result.}). */
	public record Result(boolean ok, String key) {
		static final Result OK = new Result(true, "ok");

		static Result fail(String key) {
			return new Result(false, key);
		}

		public Component message() {
			return Component.translatable("screen.trimsgalore.tuner.result." + key);
		}
	}

	/** Packet entry: the player's open tuner menu with that id, the cooldown, then {@code action}; failures go to the action bar. */
	public static void handle(ServerPlayer player, int containerId, java.util.function.Function<DustTunerMenu, Result> action) {
		if (!(player.containerMenu instanceof DustTunerMenu menu) || menu.containerId != containerId || !menu.stillValid(player)) {
			return;
		}
		long now = player.level().getGameTime();
		Long last = LAST_ACTION.get(player.getUUID());
		if (last != null && now - last >= 0 && now - last < COOLDOWN_TICKS) {
			player.sendOverlayMessage(Result.fail("cooldown").message());
			return;
		}
		LAST_ACTION.put(player.getUUID(), now);
		Result result = action.apply(menu);
		if (!result.ok() && !"knowledge".equals(result.key())) { // KnowledgeGate.allow already told the player what level is needed
			player.sendOverlayMessage(result.message());
		}
		menu.broadcastChanges();
	}

	/** Packet entry for Layout: only the player's open tuner menu with that id takes it (checked and rate-guarded there). */
	public static void handleLayout(ServerPlayer player, int containerId, List<net.minecraft.world.item.Item> items) {
		if (player.containerMenu instanceof DustTunerMenu menu && menu.containerId == containerId) {
			menu.requestLayout(items, player.registryAccess());
		}
	}

	static void forget(UUID player) {
		LAST_ACTION.remove(player);
	}

	/** Parses the sent shades into a design; empty if any is not opaque or the count is wrong. */
	static Optional<DustDesign> design(List<Integer> shades, TunerSettings settings) {
		if (shades.size() != TrimPalette.SIZE || shades.stream().anyMatch(c -> c >>> 24 != 0xFF)) {
			return Optional.empty();
		}
		return Optional.of(new DustDesign(shades, settings.style(), settings.glow()));
	}

	/** Craft {@code count} tuned dusts of the design into the output slot, paying the server's own bill. */
	public static Result craft(ServerPlayer player, DustTunerMenu menu, List<Integer> shades, TunerSettings sent, int count) {
		TunerSettings settings = sent.sanitized();
		DustTuning tuning = DustTuning.current().withPerCraft(player.level().getGameRules().get(EasierRecipes.RULE.get()));
		PigmentTable table = PigmentTable.current();
		Optional<DustDesign> design = design(shades, settings);
		if (design.isEmpty()) {
			return Result.fail("bad_design");
		}
		if (count < 1 || count > tuning.maxCount()) {
			return Result.fail("bad_count");
		}
		if (table.isEmpty()) {
			return Result.fail("no_pigments");
		}
		DustBill bill = DustPricing.price(design.get(), count, table, tuning);
		ItemStack result = tunedDust(TrimPalette.of(design.get().shades().stream().mapToInt(Integer::intValue).toArray()), settings, count);
		ItemStack output = menu.getSlotItem(DustTunerMenu.OUTPUT_SLOT);
		if (!output.isEmpty() && (!ItemStack.isSameItemSameComponents(output, result) || output.getCount() + count > output.getMaxStackSize())) {
			return Result.fail("output_full");
		}
		if (!KnowledgeGate.allow(player, KnowledgeGate.dustLevel(result))) {
			return Result.fail("knowledge");
		}
		if (!player.hasInfiniteMaterials() // creative: free, nothing needed in the slots
			&& !TunerBill.consume(menu.ingredients(), TunerBill.craft(bill, tuning, settings.style()))) {
			return Result.fail("missing");
		}
		menu.setSlotItem(DustTunerMenu.OUTPUT_SLOT, output.isEmpty() ? result : output.copyWithCount(output.getCount() + count));
		io.github.mackle449.trimsgalore.advancement.TrimsGaloreTriggers.TUNE_DUST.get().trigger(player, "craft");
		playCraft(player, menu);
		return Result.OK;
	}

	/** Rewrite the dust in the dust slot with the design, paying only for what the design adds. */
	public static Result modify(ServerPlayer player, DustTunerMenu menu, List<Integer> shades, TunerSettings sent) {
		TunerSettings settings = sent.sanitized();
		DustTuning tuning = DustTuning.current().withPerCraft(player.level().getGameRules().get(EasierRecipes.RULE.get()));
		PigmentTable table = PigmentTable.current();
		ItemStack dust = menu.getSlotItem(DustTunerMenu.DUST_SLOT);
		if (!DustTunerMenu.isDust(dust)) {
			return Result.fail("no_dust");
		}
		Optional<DustDesign> design = design(shades, settings);
		if (design.isEmpty()) {
			return Result.fail("bad_design");
		}
		if (table.isEmpty()) {
			return Result.fail("no_pigments");
		}
		if (!modifyAllowed(dust, settings)) {
			return Result.fail("style_locked");
		}
		DustBill bill = DustPricing.price(design.get(), 1, table, tuning);
		ItemStack result = TunedDust.isSpecial(dust) ? specialDust(dust, settings)
			: tunedDust(TrimPalette.of(design.get().shades().stream().mapToInt(Integer::intValue).toArray()), settings, dust.getCount());
		if (!KnowledgeGate.allow(player, KnowledgeGate.dustLevel(result))) {
			return Result.fail("knowledge");
		}
		List<TunerBill.Row> rows = TunerBill.modify(dust, bill, settings, table, tuning);
		if (!player.hasInfiniteMaterials() && !TunerBill.consume(menu.ingredients(), rows)) { // creative: free
			return Result.fail("missing");
		}
		menu.setSlotItem(DustTunerMenu.DUST_SLOT, result);
		io.github.mackle449.trimsgalore.advancement.TrimsGaloreTriggers.TUNE_DUST.get().trigger(player, "modify");
		playCraft(player, menu);
		return Result.OK;
	}

	private static void playCraft(ServerPlayer player, DustTunerMenu menu) {
		menu.pos().ifPresent(pos -> {
			TrimsGaloreSounds.playAt(player.level(), pos, TrimsGaloreSounds.TUNER_CRAFT.get());
			TrimsGaloreSounds.playAt(player.level(), pos, TrimsGaloreSounds.TUNER_CRAFT_CHIME.get());
		});
	}

	/**
	 * True if Modify may write {@code settings} onto {@code dust}: a special dust stays special, so it keeps its own
	 * style (its preset's settings and glow may change); any other dust takes any settings.
	 */
	public static boolean modifyAllowed(ItemStack dust, TunerSettings settings) {
		if (!TunedDust.isSpecial(dust)) {
			return true;
		}
		TrimStyleComponent own = dust.get(TrimsGaloreComponents.STYLE.get());
		return settings.style().isPresent() && TrimStyles.same(own.style().get(), settings.style().get());
	}

	/** A special dust after Modify: still palette None and its style; the new glow and params (on {@code tuned}). */
	static ItemStack specialDust(ItemStack dust, TunerSettings settings) {
		ItemStack out = dust.copy();
		TrimStyleComponent own = dust.get(TrimsGaloreComponents.STYLE.get());
		out.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(own.style(), settings.glow()));
		out.set(TrimsGaloreComponents.TUNED.get(), new TunedDust(Optional.empty(), settings.params()));
		return out;
	}

	/** {@code count} tuned dusts: these colors and settings, named "Tuned Dust". */
	public static ItemStack tunedDust(TrimPalette palette, TunerSettings settings, int count) {
		ItemStack out = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get(), count);
		out.set(TrimsGaloreComponents.TUNED.get(), new TunedDust(palette, settings.style().isPresent() ? settings.params() : Optional.empty()));
		if (settings.style().isPresent() || settings.glow()) {
			out.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(settings.style(), settings.glow()));
		}
		out.set(DataComponents.ITEM_NAME, Component.translatable("item.trimsgalore.tuned_dust"));
		return out;
	}
}
