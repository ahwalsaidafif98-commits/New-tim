package io.github.mackle449.trimsgalore.journal;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.platform.PlayerData;
import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;

/**
 * The player's saved dusts (user, 2026-11-18: at most {@link JournalData#MAX_ENTRIES}). Same persistence as
 * {@link io.github.mackle449.trimsgalore.knowledge.Knowledge}: a player attachment, kept on death, synced to the owner.
 * The journal item only opens a view of it, so a lost journal costs nothing.
 *
 * <p>The client packets act on the sender only. Saving reads the offhand and consumes nothing: a written trim
 * template saves its design (own list, {@link JournalData#MAX_DESIGNS}), a dust or trimmed armor its dust look; it
 * refuses anything else, a full list and an exact duplicate. Designs have their own rename and delete packets.
 */
public final class Journal {
	public static final PlayerData<JournalData> DATA = Services.PLAYER_DATA.create(TrimsGalore.id("journal"),
		JournalData.CODEC, JournalData.STREAM_CODEC, JournalData.EMPTY);

	public enum Result {
		SAVED("saved"),
		/** The offhand holds neither a dust nor a trimmed armor piece. */
		NOTHING_HELD("nothing"),
		FULL("full"),
		DUPLICATE("duplicate");

		private final String key;

		Result(String key) {
			this.key = key;
		}
	}

	private Journal() {
	}

	/** Forces the attachment's registration and registers the packets. */
	public static void register() {
		Services.NETWORK.registerServerbound(SaveHeldDustPayload.TYPE, SaveHeldDustPayload.STREAM_CODEC,
			(payload, player) -> saveHeld(player));
		Services.NETWORK.registerServerbound(RenameJournalEntryPayload.TYPE, RenameJournalEntryPayload.STREAM_CODEC,
			(payload, player) -> rename(player, payload.index(), payload.name()));
		Services.NETWORK.registerServerbound(DeleteJournalEntryPayload.TYPE, DeleteJournalEntryPayload.STREAM_CODEC,
			(payload, player) -> delete(player, payload.index()));
		Services.NETWORK.registerServerbound(RenameJournalDesignPayload.TYPE, RenameJournalDesignPayload.STREAM_CODEC,
			(payload, player) -> renameDesign(player, payload.index(), payload.name()));
		Services.NETWORK.registerServerbound(DeleteJournalDesignPayload.TYPE, DeleteJournalDesignPayload.STREAM_CODEC,
			(payload, player) -> deleteDesign(player, payload.index()));
	}

	public static JournalData data(Player player) {
		return DATA.get(player);
	}

	/** Saves the look of the dust or trimmed armor in the player's offhand; tells the player (action bar) what happened. */
	public static Result saveHeld(ServerPlayer player) {
		Optional<TrimDesign> design = readDesign(player.getItemInHand(InteractionHand.OFF_HAND));
		if (design.isPresent()) {
			return saveDesign(player, design.get());
		}
		JournalData data = data(player);
		Optional<JournalEntry> read = read(player.registryAccess(), player.getItemInHand(InteractionHand.OFF_HAND), "Dust " + (data.size() + 1));
		Result result;
		if (read.isEmpty()) {
			result = Result.NOTHING_HELD;
		} else if (data.isFull()) {
			result = Result.FULL;
		} else if (data.hasLook(read.get())) {
			result = Result.DUPLICATE;
		} else {
			DATA.set(player, data.with(read.get()));
			io.github.mackle449.trimsgalore.advancement.TrimsGaloreTriggers.JOURNAL_SAVE.get().trigger(player, "dust");
			result = Result.SAVED;
		}
		Component message = result == Result.SAVED
			? Component.translatable("trimsgalore.journal.saved", read.get().name(), data.size() + 1, JournalData.MAX_ENTRIES)
			: Component.translatable("trimsgalore.journal." + result.key, JournalData.MAX_ENTRIES);
		player.sendOverlayMessage(message);
		return result;
	}

	/** The design a written trim template carries (valid by construction: the component's codecs validate it), if any. */
	public static Optional<TrimDesign> readDesign(ItemStack stack) {
		return stack.is(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()) ? Optional.ofNullable(stack.get(TrimsGaloreComponents.DESIGN.get())) : Optional.empty();
	}

	/** Saves {@code design} (named by itself, else "Design N"); refuses a full list and an exact duplicate drawing. Consumes nothing. */
	private static Result saveDesign(ServerPlayer player, TrimDesign design) {
		JournalData data = data(player);
		TrimDesign named = JournalData.named(design, data.designs().size() + 1);
		Result result;
		if (data.designsFull()) {
			result = Result.FULL;
		} else if (data.hasDesign(named)) {
			result = Result.DUPLICATE;
		} else {
			DATA.set(player, data.withDesign(named));
			io.github.mackle449.trimsgalore.advancement.TrimsGaloreTriggers.JOURNAL_SAVE.get().trigger(player, "design");
			result = Result.SAVED;
		}
		Component message = result == Result.SAVED
			? Component.translatable("trimsgalore.journal.design_saved", named.name().orElse(""), data.designs().size() + 1, JournalData.MAX_DESIGNS)
			: Component.translatable("trimsgalore.journal.design_" + result.key, JournalData.MAX_DESIGNS);
		player.sendOverlayMessage(message);
		return result;
	}

	/** Renames saved design {@code index} to the cleaned {@code name}; false (nothing changes) for a bad index or an empty name. */
	public static boolean renameDesign(ServerPlayer player, int index, String name) {
		JournalData data = data(player);
		Optional<String> clean = TrimDesign.cleanName(name);
		if (!data.validDesignIndex(index) || clean.isEmpty()) {
			return false;
		}
		DATA.set(player, data.designRenamed(index, clean.get()));
		return true;
	}

	/** Deletes saved design {@code index}; false for a bad index. */
	public static boolean deleteDesign(ServerPlayer player, int index) {
		JournalData data = data(player);
		if (!data.validDesignIndex(index)) {
			return false;
		}
		DATA.set(player, data.withoutDesign(index));
		return true;
	}

	/** Renames entry {@code index} to the cleaned {@code name}; false (nothing changes) for a bad index or an empty name. */
	public static boolean rename(ServerPlayer player, int index, String name) {
		JournalData data = data(player);
		Optional<String> clean = TrimDesign.cleanName(name);
		if (!data.validIndex(index) || clean.isEmpty()) {
			return false;
		}
		DATA.set(player, data.renamed(index, clean.get()));
		return true;
	}

	/** Deletes entry {@code index}; false for a bad index. */
	public static boolean delete(ServerPlayer player, int index) {
		JournalData data = data(player);
		if (!data.validIndex(index)) {
			return false;
		}
		DATA.set(player, data.without(index));
		return true;
	}

	/**
	 * The dust look {@code stack} stands for, named {@code name} (also used by the client to preview a save): a dust (its composition, or a special dust's
	 * style), or armor with a trim (ours, or vanilla's whose material becomes a single-material blend). Empty for
	 * anything else. A dust's mortar parts are not stored on it, so they are never known here.
	 */
	public static Optional<JournalEntry> read(RegistryAccess registries, ItemStack stack, String name) {
		if (stack.is(TrimsGaloreItems.TRIMMING_DUST.get())) {
			return fromDust(stack, name);
		}
		TrimsGaloreTrim trim = stack.get(TrimsGaloreComponents.TRIM.get());
		if (trim != null) {
			Optional<PaletteSource> palette = switch (trim.palette()) {
				case PaletteSource.Ref ref -> material(registries, ref.paletteId()).map(key -> new PaletteSource.Blend(DustComposition.of(key)));
				default -> Optional.of(trim.palette());
			};
			return palette.map(p -> make(name, p, trim.style().flatMap(Journal::styleId), trim.glow()));
		}
		ArmorTrim vanilla = stack.get(DataComponents.TRIM);
		if (vanilla != null) {
			return vanilla.material().unwrapKey().map(key -> make(name, new PaletteSource.Blend(DustComposition.of(key)), Optional.empty(), false));
		}
		return Optional.empty();
	}

	private static Optional<JournalEntry> fromDust(ItemStack stack, String name) {
		TrimStyleComponent style = stack.get(TrimsGaloreComponents.STYLE.get());
		Optional<Identifier> styleId = style == null ? Optional.empty() : style.style().flatMap(Journal::styleId);
		boolean glow = style != null && style.glow();
		DustComposition composition = stack.get(TrimsGaloreComponents.DUST.get());
		if (composition != null) {
			return Optional.of(make(name, new PaletteSource.Blend(composition), styleId, glow));
		}
		io.github.mackle449.trimsgalore.trim.TunedDust tuned = stack.get(TrimsGaloreComponents.TUNED.get());
		if (tuned != null) { // tuned dust: its colors and Advanced params (a special dust tuned at the tuner has params only)
			PaletteSource palette = tuned.palette().<PaletteSource>map(PaletteSource.Colors::new).orElseGet(PaletteSource.None::new);
			if (palette instanceof PaletteSource.None && styleId.isEmpty()) {
				return Optional.empty();
			}
			JournalEntry entry = make(name, palette, styleId, glow);
			return Optional.of(styleId.isPresent() ? entry.withParams(tuned.params()) : entry);
		}
		// Special dust has only a style.
		return styleId.map(id -> make(name, new PaletteSource.None(), styleId, glow));
	}

	private static JournalEntry make(String name, PaletteSource palette, Optional<Identifier> style, boolean glow) {
		return new JournalEntry(name, palette, style, glow, List.of(), Optional.empty());
	}

	private static Optional<Identifier> styleId(Holder<TrimStyle> style) {
		return style.unwrapKey().map(ResourceKey::identifier);
	}

	/** The material whose palette id is {@code paletteId} (a vanilla-style trim names its palette, not its material). */
	private static Optional<ResourceKey<TrimMaterial>> material(RegistryAccess registries, Identifier paletteId) {
		return registries.lookupOrThrow(Registries.TRIM_MATERIAL).listElements()
			.filter(h -> h.value().paletteId().equals(paletteId))
			.findFirst().flatMap(h -> h.unwrapKey());
	}
}
