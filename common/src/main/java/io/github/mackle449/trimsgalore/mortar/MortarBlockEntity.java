package io.github.mackle449.trimsgalore.mortar;

import io.github.mackle449.trimsgalore.EasierRecipes;
import io.github.mackle449.trimsgalore.advancement.TrimsGaloreTriggers;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevels;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The mortar's bowl: up to {@link MortarRules#CAPACITY} single items, in insertion order, and the grind progress
 * (clicks so far). Server-authoritative; every change is synced so the renderer can draw the contents and progress.
 * Changing the contents resets the progress; breaking the block drops the contents.
 */
public class MortarBlockEntity extends BlockEntity {
	private static final String PROGRESS = "progress";

	private final NonNullList<ItemStack> items = NonNullList.withSize(MortarRules.CAPACITY, ItemStack.EMPTY);
	private int progress;

	public MortarBlockEntity(BlockPos pos, BlockState state) {
		super(Mortars.BLOCK_ENTITY.get(), pos, state);
	}

	/** The items in the bowl, oldest first (copies are not made: do not modify). */
	public List<ItemStack> contents() {
		List<ItemStack> out = new ArrayList<>();
		for (ItemStack stack : items) {
			if (!stack.isEmpty()) {
				out.add(stack);
			}
		}
		return out;
	}

	public int count() {
		return contents().size();
	}

	public int progress() {
		return progress;
	}

	/** Grind clicks the current contents take. */
	public int steps() {
		return MortarRules.steps(count());
	}

	/** Puts one of {@code held} into the bowl (consumed unless the player has infinite materials); false if full. */
	public boolean insert(ItemStack held, Player player) {
		int slot = count();
		if (slot >= MortarRules.CAPACITY) {
			return false;
		}
		items.set(slot, held.copyWithCount(1));
		held.consume(1, player);
		progress = 0;
		changed();
		return true;
	}

	/** Takes the last item out of the bowl (empty if the bowl is empty). */
	public ItemStack removeLast() {
		int slot = count() - 1;
		if (slot < 0) {
			return ItemStack.EMPTY;
		}
		ItemStack out = items.get(slot);
		items.set(slot, ItemStack.EMPTY);
		progress = 0;
		changed();
		return out;
	}

	/** The result of grinding the current contents for {@code player} (knowledge applies). */
	public MortarRules.Result result(Player player) {
		HolderLookup.Provider registries = level == null ? null : level.registryAccess();
		List<MortarRules.Part> parts = contents().stream().map(s -> MortarRules.part(s, registries)).toList();
		return MortarRules.grind(parts, KnowledgeLevels.current(), Knowledge.effectiveLevel(player),
			level instanceof ServerLevel server && server.getGameRules().get(EasierRecipes.RULE.get()) ? MortarRules.CAPACITY : 1);
	}

	/**
	 * One grind step: a refusal (nothing changes) or a step forward; the last step pops the dusts and any leftover
	 * items out on top and empties the bowl.
	 */
	public MortarRules.Result grind(ServerLevel level, Player player) {
		MortarRules.Result result = result(player);
		if (!(result instanceof MortarRules.Result.Ok ok)) {
			return result;
		}
		List<ItemStack> contents = contents();
		for (int i = 0; i < 6; i++) { // 6 specks, each from a random part of the bowl
			ItemStack sample = contents.get(level.getRandom().nextInt(contents.size()));
			level.sendParticles(MortarParticles.of(sample, level.getRandom()),
				worldPosition.getX() + 0.5, worldPosition.getY() + 0.35, worldPosition.getZ() + 0.5, 1, 0.12, 0.05, 0.12, 0.05);
		}
		progress++;
		if (progress < steps()) {
			level.playSound(null, worldPosition, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.35F, 1.4F + level.getRandom().nextFloat() * 0.3F);
			changed();
			return result;
		}
		items.clear();
		progress = 0;
		changed();
		for (MortarRules.Product product : ok.products()) {
			Block.popResourceFromFace(level, worldPosition, Direction.UP, product.toStack());
			if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
				TrimsGaloreTriggers.GRIND_DUST.get().trigger(sp, product.style().flatMap(TrimsGaloreTriggers::styleId), product.glow(), product.composition() == null);
			}
		}
		for (int leftover : ok.leftovers()) {
			Block.popResourceFromFace(level, worldPosition, Direction.UP, contents.get(leftover));
		}
		level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6F, 0.9F);
		return result;
	}

	private void changed() {
		setChanged();
		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		items.clear();
		net.minecraft.world.ContainerHelper.loadAllItems(input, items);
		progress = input.getIntOr(PROGRESS, 0);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		net.minecraft.world.ContainerHelper.saveAllItems(output, items, true);
		output.putInt(PROGRESS, progress);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveCustomOnly(registries);
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		if (level != null) {
			Containers.dropContents(level, pos, items);
		}
	}
}
