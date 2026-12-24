package io.github.mackle449.trimsgalore.station;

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

/** The trimming station: using it opens {@link TrimmingStationMenu} (like a smithing table, no block entity). */
public class TrimmingStationBlock extends Block {
	public static final Component TITLE = Component.translatable("container.trimsgalore.trimming_station");

	public TrimmingStationBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
		return new Provider(level, pos);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!level.isClientSide() && player instanceof ServerPlayer server && KnowledgeGate.allowFeature(server, KnowledgeGate.TRIMMING_STATION)) {
			Services.MENUS.open(server, getMenuProvider(state, level, pos));
		}
		return InteractionResult.SUCCESS;
	}

	private record Provider(Level level, BlockPos pos) implements MenuProvider {
		@Override
		public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
			return new TrimmingStationMenu(containerId, inventory, ContainerLevelAccess.create(level, pos));
		}

		@Override
		public Component getDisplayName() {
			return TITLE;
		}
	}
}
