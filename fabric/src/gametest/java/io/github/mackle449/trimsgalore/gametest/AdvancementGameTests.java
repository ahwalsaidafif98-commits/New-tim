package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.advancement.TrimsGaloreTriggers;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.mortar.MortarBlockEntity;
import io.github.mackle449.trimsgalore.mortar.Mortars;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.level.GameType;

/** The Trims Galore advancement tab: custom triggers fire from the real code paths and grant the advancements. */
public class AdvancementGameTests {
	private static final BlockPos POS = new BlockPos(1, 2, 1);
	private static final String[] STYLES = {"slime", "pulsing", "twinkling", "magmatic", "echoing", "gateway", "voided"};

	/** A knowledgeable survival player whose advancements are listening (a mock player is not in the player list). */
	private static ServerPlayer player(GameTestHelper helper, int knowledge) {
		ServerPlayer player = Knows.player(helper, knowledge);
		player.setGameMode(GameType.SURVIVAL);
		var server = helper.getLevel().getServer();
		player.getAdvancements().reload(server.getAdvancements());
		return player;
	}

	private static boolean done(GameTestHelper helper, ServerPlayer player, String id) {
		AdvancementHolder holder = helper.getLevel().getServer().getAdvancements().get(TrimsGalore.id(id));
		helper.assertTrue(holder != null, "advancement " + id + " is not loaded");
		return player.getAdvancements().getOrStartProgress(holder).isDone();
	}

	private static void grind(GameTestHelper helper, ServerPlayer player, ItemStack... items) {
		io.github.mackle449.trimsgalore.mortar.MortarBlock.forget(player); // a previous grind's grace window must not turn inserts into grinds
		helper.setBlock(POS, Mortars.BLOCK.get());
		MortarBlockEntity mortar = (MortarBlockEntity) helper.getBlockEntity(POS, MortarBlockEntity.class);
		for (ItemStack item : items) {
			player.setItemInHand(InteractionHand.MAIN_HAND, item.copy());
			helper.useBlock(POS, player);
		}
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		for (int i = 0; i < mortar.steps(); i++) {
			helper.useBlock(POS, player);
		}
	}

	private static ItemStack colored() {
		ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		dust.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(TrimMaterials.GOLD));
		return dust;
	}

	@GameTest
	public void grindingDustGrantsDustButNotTheStyleBranch(GameTestHelper helper) {
		ServerPlayer player = player(helper, 100);
		grind(helper, player, new ItemStack(Items.GOLD_INGOT));
		helper.assertTrue(done(helper, player, "dust"), "Dust to Dust after the first grind");
		helper.assertTrue(!done(helper, player, "glow") && !done(helper, player, "slime") && !done(helper, player, "nether"), "plain dust is no style or glow");
		helper.succeed();
	}

	@GameTest
	public void styleGroupGoalNeedsOneOfItsStyles(GameTestHelper helper) {
		ServerPlayer player = player(helper, 100);
		grind(helper, player, colored(), new ItemStack(Items.BLAZE_POWDER)); // Pulsing
		helper.assertTrue(done(helper, player, "nether"), "Nether Fashion for Pulsing dust");
		helper.assertTrue(!done(helper, player, "slime") && !done(helper, player, "portal") && !done(helper, player, "every"), "no other style branch");
		grind(helper, player, colored(), new ItemStack(Items.GLOW_INK_SAC));
		helper.assertTrue(done(helper, player, "glow"), "Glow Up");
		helper.succeed();
	}

	@GameTest
	public void journalSavesGrantTheirOwnAdvancementByKind(GameTestHelper helper) {
		ServerPlayer player = player(helper, 100);
		ItemStack template = new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get());
		template.set(TrimsGaloreComponents.DESIGN.get(), new io.github.mackle449.trimsgalore.trim.TrimDesign(Optional.of("Wing"),
			io.github.mackle449.trimsgalore.trim.Cells.empty().with(10, 10, io.github.mackle449.trimsgalore.trim.Cells.DRAWN),
			io.github.mackle449.trimsgalore.trim.Cells.empty()));
		player.setItemInHand(InteractionHand.OFF_HAND, template);
		helper.assertTrue(io.github.mackle449.trimsgalore.journal.Journal.saveHeld(player) == io.github.mackle449.trimsgalore.journal.Journal.Result.SAVED, "design not saved");
		helper.assertTrue(done(helper, player, "save_design") && !done(helper, player, "keep"), "a design grants For the Archives, not Keepsake");

		ServerPlayer other = player(helper, 100);
		other.setItemInHand(InteractionHand.OFF_HAND, colored());
		helper.assertTrue(io.github.mackle449.trimsgalore.journal.Journal.saveHeld(other) == io.github.mackle449.trimsgalore.journal.Journal.Result.SAVED, "dust not saved");
		helper.assertTrue(done(helper, other, "keep") && !done(helper, other, "save_design"), "a dust grants Keepsake, not For the Archives");
		helper.succeed();
	}

	@GameTest
	public void knowledgeCountGrantsTheLadder(GameTestHelper helper) {
		ServerPlayer player = player(helper, 0);
		io.github.mackle449.trimsgalore.knowledge.Knowledge.setLevel(player, 6);
		helper.assertTrue(done(helper, player, "k6") && !done(helper, player, "k10"), "6 patterns: Apprentice only");
		io.github.mackle449.trimsgalore.knowledge.Knowledge.setLevel(player, 18);
		helper.assertTrue(done(helper, player, "k10") && done(helper, player, "k15") && done(helper, player, "k18"), "18 patterns: the whole ladder");
		helper.succeed();
	}

	private static void wear(GameTestHelper helper, ServerPlayer player, String style) {
		var registries = helper.getLevel().registryAccess();
		TrimsGaloreTrim trim = new TrimsGaloreTrim(registries.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.COAST),
			new PaletteSource.None(), Optional.of(registries.lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(style)))));
		Item[] pieces = {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		for (int i = 0; i < 4; i++) {
			ItemStack piece = new ItemStack(pieces[i]);
			piece.set(TrimsGaloreComponents.TRIM.get(), trim);
			player.setItemSlot(slots[i], piece);
		}
		TrimsGaloreTriggers.checkSet(player);
	}

	@GameTest
	public void fullSpecialSetsGrantTheirChallengeAndTheCapstoneOnlyAfterAllSeven(GameTestHelper helper) {
		ServerPlayer player = player(helper, 100);
		for (int i = 0; i < STYLES.length; i++) {
			helper.assertTrue(!done(helper, player, "set_all"), "Fashion Icon waits for all seven (after " + i + ")");
			wear(helper, player, STYLES[i]);
			helper.assertTrue(done(helper, player, "set_" + STYLES[i]), "set_" + STYLES[i]);
			for (int j = i + 1; j < STYLES.length; j++) {
				helper.assertTrue(!done(helper, player, "set_" + STYLES[j]), "only worn styles: set_" + STYLES[j] + " after " + i);
			}
		}
		helper.assertTrue(done(helper, player, "set_all"), "Fashion Icon after all seven");
		helper.succeed();
	}

	@GameTest
	public void mixedPiecesAreNoSet(GameTestHelper helper) {
		ServerPlayer player = player(helper, 100);
		wear(helper, player, "voided");
		ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET).copy();
		boots.remove(TrimsGaloreComponents.TRIM.get());
		player.setItemSlot(EquipmentSlot.FEET, boots);
		helper.assertTrue(TrimsGaloreTriggers.wornSpecialSet(player).isEmpty(), "an untrimmed piece breaks the set");
		helper.succeed();
	}
}
