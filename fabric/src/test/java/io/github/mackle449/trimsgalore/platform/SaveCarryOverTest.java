package io.github.mackle449.trimsgalore.platform;

import static io.github.mackle449.trimsgalore.platform.SaveCarryOver.FABRIC;
import static io.github.mackle449.trimsgalore.platform.SaveCarryOver.NEOFORGE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

/** Fixtures use the shapes the loaders really save: Fabric stores the value, NeoForge stores {@code {v: value}}. */
class SaveCarryOverTest {
	private static final String JOURNAL = "trimsgalore:journal";
	private static final String KNOWLEDGE = "trimsgalore:knowledge";

	private static CompoundTag journal() {
		CompoundTag value = new CompoundTag();
		value.put("designs", new ListTag());
		value.put("entries", new ListTag());
		return value;
	}

	private static ListTag knowledge() {
		ListTag value = new ListTag();
		value.add(StringTag.valueOf("minecraft:coast"));
		return value;
	}

	private static CompoundTag wrap(Tag value) {
		CompoundTag wrapped = new CompoundTag();
		wrapped.put("v", value);
		return wrapped;
	}

	private static CompoundTag attachments(SaveCarryOver.SaveLayout layout, Tag journal, Tag knowledge) {
		CompoundTag compound = new CompoundTag();
		compound.put(JOURNAL, layout.wrapped() ? wrap(journal) : journal);
		compound.put(KNOWLEDGE, layout.wrapped() ? wrap(knowledge) : knowledge);
		return compound;
	}

	private static CompoundTag player(SaveCarryOver.SaveLayout layout) {
		CompoundTag player = new CompoundTag();
		player.putInt("XpLevel", 4);
		player.put(layout.key(), attachments(layout, journal(), knowledge()));
		return player;
	}

	@Test
	void fabricSaveLoadsOnNeoForge() {
		CompoundTag tag = player(FABRIC);
		SaveCarryOver.migrate(tag, NEOFORGE);
		CompoundTag expected = player(NEOFORGE);
		assertEquals(expected, tag);
		assertFalse(tag.contains(FABRIC.key()));
	}

	@Test
	void neoForgeSaveLoadsOnFabric() {
		CompoundTag tag = player(NEOFORGE);
		SaveCarryOver.migrate(tag, FABRIC);
		assertEquals(player(FABRIC), tag);
	}

	@Test
	void bothPresentKeepsOwnAndDropsOther() {
		CompoundTag tag = player(FABRIC);
		CompoundTag own = attachments(NEOFORGE, new CompoundTag(), new ListTag());
		tag.put(NEOFORGE.key(), own);
		SaveCarryOver.migrate(tag, NEOFORGE);
		assertEquals(attachments(NEOFORGE, new CompoundTag(), new ListTag()), tag.get(NEOFORGE.key()));
		assertFalse(tag.contains(FABRIC.key()));
	}

	@Test
	void neitherLayoutChangesNothing() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("XpLevel", 4);
		CompoundTag before = tag.copy();
		SaveCarryOver.migrate(tag, NEOFORGE);
		assertEquals(before, tag);
	}

	@Test
	void ownCompoundIsCreatedWhenAbsent() {
		CompoundTag tag = player(FABRIC);
		assertFalse(tag.contains(NEOFORGE.key()));
		SaveCarryOver.migrate(tag, NEOFORGE);
		assertTrue(tag.get(NEOFORGE.key()) instanceof CompoundTag);
	}

	@Test
	void foreignIdsAreNeverTouched() {
		CompoundTag tag = player(FABRIC);
		CompoundTag fabric = tag.getCompound(FABRIC.key()).orElseThrow();
		fabric.putInt("othermod:thing", 7);
		CompoundTag own = new CompoundTag();
		own.putInt("othermod:own", 1);
		tag.put(NEOFORGE.key(), own);
		SaveCarryOver.migrate(tag, NEOFORGE);
		assertEquals(7, tag.getCompound(FABRIC.key()).orElseThrow().getInt("othermod:thing").orElseThrow());
		assertEquals(1, tag.getCompound(NEOFORGE.key()).orElseThrow().getInt("othermod:own").orElseThrow());
		assertFalse(tag.getCompound(FABRIC.key()).orElseThrow().contains(JOURNAL));
	}

	@Test
	void emptiedOtherCompoundIsRemoved() {
		CompoundTag tag = player(NEOFORGE);
		SaveCarryOver.migrate(tag, FABRIC);
		assertFalse(tag.contains(NEOFORGE.key()));
	}

	@Test
	void malformedWrappedEntryIsLeftAsIs() {
		CompoundTag tag = player(NEOFORGE);
		CompoundTag neo = tag.getCompound(NEOFORGE.key()).orElseThrow();
		neo.put(JOURNAL, StringTag.valueOf("junk"));
		SaveCarryOver.migrate(tag, FABRIC);
		assertEquals(StringTag.valueOf("junk"), tag.getCompound(NEOFORGE.key()).orElseThrow().get(JOURNAL));
		assertEquals(knowledge(), tag.getCompound(FABRIC.key()).orElseThrow().get(KNOWLEDGE));
		tag.put(FABRIC.key(), StringTag.valueOf("junk"));
		SaveCarryOver.migrate(tag, FABRIC);
		assertEquals(StringTag.valueOf("junk"), tag.get(FABRIC.key()));
	}

	@Test
	void roundTripFabricNeoForgeFabricIsTheStart() {
		CompoundTag tag = player(FABRIC);
		SaveCarryOver.migrate(tag, NEOFORGE);
		SaveCarryOver.migrate(tag, FABRIC);
		assertEquals(player(FABRIC), tag);
	}
}
