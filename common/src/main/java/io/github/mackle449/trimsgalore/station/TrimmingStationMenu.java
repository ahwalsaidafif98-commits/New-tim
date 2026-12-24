package io.github.mackle449.trimsgalore.station;

import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The trimming station's menu: one input slot (a blank or a written trim template), one take-only output slot, and
 * the player inventory. Items left in either slot go back to the player on close (a written template in the output
 * is a finished write, so it is returned too).
 *
 * <p>The menu itself never writes: {@link DesignWriter} does, when the client's Write packet arrives. A written
 * template in the input feeds its design to the client editor; only a Write consumes it (a rewrite).
 */
public class TrimmingStationMenu extends AbstractContainerMenu {
	public static final int INPUT_SLOT = 0;
	public static final int OUTPUT_SLOT = 1;
	private static final int INVENTORY_START = 2;
	private static final int INVENTORY_END = INVENTORY_START + 36;
	private static final int HOTBAR_START = INVENTORY_END - 9;

	/** Slot positions in the screen's coordinates (see {@code TrimmingStationScreen}). */
	public static final int INPUT_X = 222;
	public static final int INPUT_Y = 98;
	public static final int OUTPUT_X = 266;
	public static final int OUTPUT_Y = 98;
	public static final int INVENTORY_X = 8;
	public static final int INVENTORY_Y = 160;

	private final ContainerLevelAccess access;
	private final Container input = new SimpleContainer(1) {
		@Override
		public void setChanged() {
			super.setChanged();
			TrimmingStationMenu.this.slotsChanged(this);
		}
	};
	private final Container output = new SimpleContainer(1);

	public TrimmingStationMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, ContainerLevelAccess.NULL);
	}

	public TrimmingStationMenu(int containerId, Inventory inventory, ContainerLevelAccess access) {
		super(TrimmingStations.MENU.get(), containerId);
		this.access = access;
		addSlot(new Slot(input, 0, INPUT_X, INPUT_Y) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return isInput(stack);
			}
		});
		addSlot(new Slot(output, 0, OUTPUT_X, OUTPUT_Y) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return false;
			}
		});
		addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
	}

	/** What the input slot accepts: a blank or a written trim template. */
	public static boolean isInput(ItemStack stack) {
		return stack.is(TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get()) || stack.is(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get());
	}

	public ItemStack getInput() {
		return input.getItem(0);
	}

	public ItemStack getOutput() {
		return output.getItem(0);
	}

	/** Server side: replaces the input stack (the write consumed a template). */
	void setInput(ItemStack stack) {
		input.setItem(0, stack);
	}

	/** Server side: places the written template. */
	void setOutput(ItemStack stack) {
		output.setItem(0, stack);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack original = stack.copy();
		if (index < INVENTORY_START) {
			if (!moveItemStackTo(stack, INVENTORY_START, INVENTORY_END, true)) {
				return ItemStack.EMPTY;
			}
		} else if (isInput(stack) && getInput().isEmpty()) {
			if (!moveItemStackTo(stack, INPUT_SLOT, INPUT_SLOT + 1, false)) {
				return ItemStack.EMPTY;
			}
		} else if (index < HOTBAR_START) {
			if (!moveItemStackTo(stack, HOTBAR_START, INVENTORY_END, false)) {
				return ItemStack.EMPTY;
			}
		} else if (!moveItemStackTo(stack, INVENTORY_START, HOTBAR_START, false)) {
			return ItemStack.EMPTY;
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		if (stack.getCount() == original.getCount()) {
			return ItemStack.EMPTY;
		}
		slot.onTake(player, stack);
		return original;
	}

	/** The station's position; empty on the client. */
	Optional<BlockPos> pos() {
		return access.evaluate((level, pos) -> pos);
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(access, player, TrimmingStations.BLOCK.get());
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		access.execute((level, pos) -> {
			clearContainer(player, input);
			clearContainer(player, output);
		});
	}
}
