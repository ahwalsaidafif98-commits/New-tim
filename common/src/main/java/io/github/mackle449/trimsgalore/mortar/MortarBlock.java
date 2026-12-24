package io.github.mackle449.trimsgalore.mortar;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The mortar and pestle (no GUI). Use with an item: one goes into the bowl (only items some mortar recipe uses).
 * Use with an empty hand: grind one step ({@link MortarBlockEntity#grind}); sneaking takes the last item back out.
 * A refusal is one action-bar line saying why (at most one per second per player), and consumes nothing.
 */
public class MortarBlock extends Block implements EntityBlock {
	private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 6, 13);

	/** At most one refusal line per player per this many ticks, so spam-clicking an invalid bowl doesn't flood chat. */
	static final int REFUSAL_COOLDOWN_TICKS = 20;
	private static final Map<UUID, Long> LAST_REFUSAL = new ConcurrentHashMap<>();

	/** A use within this many ticks of the player's last grind attempt counts as another grind, not an insert. */
	public static final int GRIND_GRACE_TICKS = 10;
	private static final Map<UUID, Long> LAST_GRIND = new ConcurrentHashMap<>();

	public MortarBlock(Properties properties) {
		super(properties);
	}

	/** True if {@code player} attempted a grind less than {@link #GRIND_GRACE_TICKS} before {@code now}. */
	static boolean inGrindGrace(Player player, long now) {
		Long last = LAST_GRIND.get(player.getUUID());
		return last != null && now - last >= 0 && now - last < GRIND_GRACE_TICKS;
	}

	/** True (and records the time) if {@code player} may get a refusal line at {@code now}. */
	static boolean mayRefuse(Player player, long now) {
		Long last = LAST_REFUSAL.get(player.getUUID());
		if (last != null && now - last >= 0 && now - last < REFUSAL_COOLDOWN_TICKS) {
			return false;
		}
		LAST_REFUSAL.put(player.getUUID(), now);
		return true;
	}

	/** Forgets a player's refusal cooldown (on disconnect). */
	public static void forget(Player player) {
		LAST_REFUSAL.remove(player.getUUID());
		LAST_GRIND.remove(player.getUUID());
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new MortarBlockEntity(pos, state);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
			InteractionHand hand, BlockHitResult hit) {
		if (stack.isEmpty()) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (!(level.getBlockEntity(pos) instanceof MortarBlockEntity mortar) || !MortarRules.accepts(stack, level.registryAccess())) {
			return InteractionResult.PASS; // not a mortar ingredient: place it or use it as usual
		}
		// Spam-clicking: the product pops into the (now empty) hand, so right after a grind a click keeps grinding.
		// Server-only (the client can't know); the client predicts SUCCESS either way, as before.
		if (level instanceof ServerLevel && inGrindGrace(player, level.getGameTime())) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (level instanceof ServerLevel) {
			if (mortar.insert(stack, player)) {
				level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.6F, 1.2F);
			} else {
				player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable(MortarRules.FULL));
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof MortarBlockEntity mortar)) {
			return InteractionResult.SUCCESS;
		}
		if (player.isShiftKeyDown()) {
			ItemStack out = mortar.removeLast();
			if (!out.isEmpty()) {
				player.getInventory().placeItemBackInInventory(out, net.minecraft.util.Prediction.SERVER_ONLY); // drops it if full
				level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.6F, 1.2F);
			}
			return InteractionResult.SUCCESS;
		}
		LAST_GRIND.put(player.getUUID(), server.getGameTime());
		if (mortar.grind(server, player) instanceof MortarRules.Result.Refused refused && mayRefuse(player, server.getGameTime())) {
			player.sendOverlayMessage(refused.message());
		}
		return InteractionResult.SUCCESS;
	}
}
