package io.github.mackle449.trimsgalore.tuner;

import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeGate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The Dust Tuner: using it opens {@link DustTunerMenu} (no block entity; materials come from adjacent containers). */
public class DustTunerBlock extends Block {
	public static final Component TITLE = Component.translatable("container.trimsgalore.dust_tuner");

	public DustTunerBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
		return new Provider(level, pos);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!level.isClientSide() && player instanceof ServerPlayer server && KnowledgeGate.allowFeature(server, KnowledgeGate.DUST_TUNER)) {
			Services.MENUS.open(server, getMenuProvider(state, level, pos));
		}
		return InteractionResult.SUCCESS;
	}

	private record Provider(Level level, BlockPos pos) implements MenuProvider {
		@Override
		public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
			return new DustTunerMenu(containerId, inventory, ContainerLevelAccess.create(level, pos));
		}

		@Override
		public Component getDisplayName() {
			return TITLE;
		}
	}
}
