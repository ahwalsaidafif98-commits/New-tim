package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.journal.Journal;
import io.github.mackle449.trimsgalore.journal.JournalData;
import io.github.mackle449.trimsgalore.journal.JournalEntry;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeData;
import io.github.mackle449.trimsgalore.platform.SaveCarryOver;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.TagValueInput;

/** A player save written in NeoForge's layout loads on Fabric: the real load path moves our attachments. */
public class SaveCarryOverGameTests {
	@GameTest
	public void carryOverFromOtherLoader(GameTestHelper helper) throws IOException {
		SaveCarryOver.SaveLayout own = SaveCarryOver.FABRIC;
		SaveCarryOver.SaveLayout other = SaveCarryOver.NEOFORGE;
		KnowledgeData knowledge = new KnowledgeData(Set.of(Identifier.parse("minecraft:coast"), Identifier.parse("minecraft:dune"), Identifier.parse("minecraft:bolt")));
		JournalData journal = new JournalData(List.of(new JournalEntry("A", new PaletteSource.Blend(DustComposition.of(TrimMaterials.GOLD)),
			Optional.empty(), false, List.of(), Optional.empty())), List.of());

		CompoundTag attachments = new CompoundTag();
		attachments.put(SaveCarryOver.IDS.get(0), wrap(JournalData.CODEC.encodeStart(NbtOps.INSTANCE, journal).getOrThrow()));
		attachments.put(SaveCarryOver.IDS.get(1), wrap(KnowledgeData.CODEC.encodeStart(NbtOps.INSTANCE, knowledge).getOrThrow()));
		CompoundTag saved = new CompoundTag();
		saved.put(other.key(), attachments);
		NbtUtils.addCurrentDataVersion(saved);

		MinecraftServer server = helper.getLevel().getServer();
		NameAndId id = new NameAndId(UUID.randomUUID(), "carry-over-test");
		Path file = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id.id() + ".dat");
		Files.createDirectories(file.getParent());
		NbtIo.writeCompressed(saved, file);
		try {
			CompoundTag loaded = server.getPlayerList().loadPlayerData(id).orElseThrow();
			CompoundTag ownAttachments = loaded.getCompound(own.key()).orElseThrow();
			helper.assertTrue(ownAttachments.contains(SaveCarryOver.IDS.get(0)) && ownAttachments.contains(SaveCarryOver.IDS.get(1)), "own layout lacks our ids: " + loaded);
			helper.assertTrue(!loaded.contains(other.key()), "other layout still present: " + loaded);

			ServerPlayer player = Knows.player(helper, 0);
			player.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), loaded));
			helper.assertTrue(Knowledge.DATA.get(player).equals(knowledge), "knowledge " + Knowledge.DATA.get(player));
			helper.assertTrue(Journal.DATA.get(player).equals(journal), "journal " + Journal.DATA.get(player));
		} finally {
			Files.deleteIfExists(file);
		}
		helper.succeed();
	}

	private static CompoundTag wrap(net.minecraft.nbt.Tag value) {
		CompoundTag wrapped = new CompoundTag();
		wrapped.put("v", value);
		return wrapped;
	}
}
