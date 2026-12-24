package io.github.mackle449.trimsgalore.tuner;

import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The Dust Tuner's menu (workbench Tuner tab v189, bill slots v221): a dust slot (load a dust / Modify), a take-only
 * output, {@link TunerBill#MAX_ROWS} ingredient slots (one per bill row, user 2026-11-24: no chests), then the player
 * inventory. The client lays the ingredient slots out by its bill ({@link #setLayout}, sent as
 * {@link TunerPayloads.Layout}): slot i accepts only row i's items; items whose row went away move to the slots after
 * the rows (take-only) until taken out. Everything in the tuner's slots goes back to the player on close (no block
 * entity). Craft and Modify arrive as packets ({@link DustTuner}) and pay from the ingredient slots.
 */
public class DustTunerMenu extends AbstractContainerMenu {
	public static final int DUST_SLOT = 0;
	public static final int OUTPUT_SLOT = 1;
	public static final int INGREDIENT_START = 2;
	public static final int INGREDIENT_SLOTS = TunerBill.MAX_ROWS;
	private static final int INVENTORY_START = INGREDIENT_START + INGREDIENT_SLOTS;
	private static final int INVENTORY_END = INVENTORY_START + 36;
	private static final int HOTBAR_START = INVENTORY_END - 9;

	/** Slot positions in the screen's coordinates (workbench v189; a slot's item sits 1 px inside its 18 px frame). */
	public static final int DUST_X = 281;
	public static final int DUST_Y = 22;
	public static final int OUTPUT_X = 271;
	public static final int OUTPUT_Y = 213;
	public static final int INVENTORY_X = 8;
	public static final int INVENTORY_Y = 160;
	/** The bill's slot frames (workbench v221): 7 per row from (180, 160). */
	public static final int BILL_X = 180;
	public static final int BILL_Y = 160;
	public static final int BILL_PER_ROW = 7;

	private final ContainerLevelAccess access;
	private final Player player;
	private final Container slots2 = new SimpleContainer(2) {
		@Override
		public void setChanged() {
			super.setChanged();
			DustTunerMenu.this.slotsChanged(this);
		}
	};
	private final Container ingredients = new SimpleContainer(INGREDIENT_SLOTS) {
		@Override
		public void setChanged() {
			super.setChanged();
			DustTunerMenu.this.slotsChanged(this);
		}
	};
	/** Per bill row (ingredient slot), what it accepts: the client's layout, validated. */
	private List<TunerBill.Accepts> layout = List.of();
	private List<Item> layoutItems = List.of();
	/** Client only: the Advanced page hides every slot (the workbench draws no inventory there). */
	private boolean advancedPage;

	public DustTunerMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, ContainerLevelAccess.NULL);
	}

	public DustTunerMenu(int containerId, Inventory inventory, ContainerLevelAccess access) {
		super(DustTuners.MENU.get(), containerId);
		this.access = access;
		this.player = inventory.player;
		addSlot(new PageSlot(slots2, DUST_SLOT, DUST_X, DUST_Y) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return isDust(stack);
			}
		});
		addSlot(new PageSlot(slots2, OUTPUT_SLOT, OUTPUT_X, OUTPUT_Y) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return false;
			}
		});
		for (int i = 0; i < INGREDIENT_SLOTS; i++) {
			addSlot(new IngredientSlot(i, BILL_X + 1 + (i % BILL_PER_ROW) * 18, BILL_Y + 1 + (i / BILL_PER_ROW) * 18));
		}
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				addSlot(new InventorySlot(inventory, col + row * 9 + 9, INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
			}
		}
		for (int col = 0; col < 9; col++) {
			addSlot(new InventorySlot(inventory, col, INVENTORY_X + col * 18, INVENTORY_Y + 58));
		}
	}

	/** A tuner slot, hidden on the Advanced page. */
	private class PageSlot extends Slot {
		PageSlot(Container container, int index, int x, int y) {
			super(container, index, x, y);
		}

		@Override
		public boolean isActive() {
			return !advancedPage;
		}
	}

	/**
	 * A bill slot: active for a laid-out row or while it holds something (a row that went away: take-only). It takes only
	 * its row's items.
	 */
	private class IngredientSlot extends Slot {
		private final int row;

		IngredientSlot(int row, int x, int y) {
			super(ingredients, row, x, y);
			this.row = row;
		}

		@Override
		public boolean isActive() {
			return !advancedPage && (row < layout.size() || hasItem());
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return row < layout.size() && layout.get(row).matches().test(stack);
		}
	}

	private class InventorySlot extends Slot {
		InventorySlot(Container container, int index, int x, int y) {
			super(container, index, x, y);
		}

		@Override
		public boolean isActive() {
			return !advancedPage;
		}
	}

	/** What the dust slot takes: any trimming dust (mortar, tuned or special). */
	public static boolean isDust(ItemStack stack) {
		return stack.is(TrimsGaloreItems.TRIMMING_DUST.get());
	}

	public ItemStack getSlotItem(int index) {
		return slots2.getItem(index);
	}

	/** Server (and tests): replaces a tuner slot's stack. */
	public void setSlotItem(int index, ItemStack stack) {
		slots2.setItem(index, stack);
	}

	/** Client: the Advanced page hides every slot. */
	public void setAdvancedPage(boolean advanced) {
		advancedPage = advanced;
	}

	/** The ingredient slots (the bill is paid from them). */
	public Container ingredients() {
		return ingredients;
	}

	/** The row items the ingredient slots are laid out for (the last accepted layout). */
	public List<Item> layoutItems() {
		return layoutItems;
	}

	/**
	 * Lays the ingredient slots out for bill rows whose icons are {@code items} (bill order). Refused (false, nothing
	 * changes) unless plausible: at most {@link TunerBill#MAX_ROWS} known items, no row kind twice. On the server every
	 * held stack then moves to its row's slot (stacks of one row merge); what fits no row, or overflows its row's slot,
	 * goes to the slots after the rows (then any empty slot; with no room left, back to the player). The same layout
	 * again changes nothing. The client only records it (the server's move syncs back).
	 */
	public boolean setLayout(List<Item> items, HolderLookup.Provider registries) {
		if (items.size() > INGREDIENT_SLOTS) {
			return false;
		}
		if (items.equals(layoutItems)) {
			return true;
		}
		List<TunerBill.Accepts> next = new ArrayList<>();
		Set<String> keys = new HashSet<>();
		for (Item item : items) {
			Optional<TunerBill.Accepts> accepts = TunerBill.accepts(item, registries);
			if (accepts.isEmpty() || !keys.add(accepts.get().key())) {
				return false;
			}
			next.add(accepts.get());
		}
		layout = List.copyOf(next);
		layoutItems = List.copyOf(items);
		if (!player.level().isClientSide()) {
			rearrange();
		}
		return true;
	}

	/** Server: moves every ingredient stack to its row's slot, the rest after the rows. */
	private void rearrange() {
		List<ItemStack> held = new ArrayList<>();
		for (int i = 0; i < INGREDIENT_SLOTS; i++) {
			ItemStack s = ingredients.removeItemNoUpdate(i);
			if (!s.isEmpty()) {
				held.add(s);
			}
		}
		ItemStack[] placed = new ItemStack[INGREDIENT_SLOTS];
		Arrays.fill(placed, ItemStack.EMPTY);
		List<ItemStack> rest = new ArrayList<>();
		for (ItemStack s : held) {
			int row = -1;
			for (int r = 0; r < layout.size() && row < 0; r++) {
				if (layout.get(r).matches().test(s)) {
					row = r;
				}
			}
			if (row >= 0 && placed[row].isEmpty()) {
				placed[row] = s;
				continue;
			}
			if (row >= 0 && ItemStack.isSameItemSameComponents(placed[row], s)) {
				int move = Math.min(s.getCount(), placed[row].getMaxStackSize() - placed[row].getCount());
				placed[row].grow(move);
				s.shrink(move);
			}
			if (!s.isEmpty()) {
				rest.add(s); // no row, an overflow, or a second kind for one row (charcoal beside coal)
			}
		}
		for (ItemStack s : rest) {
			int free = emptySlot(placed, layout.size());
			if (free < 0) {
				free = emptySlot(placed, 0); // more leftovers than slots after the rows: an empty row slot
			}
			if (free >= 0) {
				placed[free] = s;
			} else {
				player.getInventory().placeItemBackInInventory(s, net.minecraft.util.Prediction.SERVER_ONLY); // no room at all: back to the player (drops if full)
			}
		}
		for (int i = 0; i < INGREDIENT_SLOTS; i++) {
			ingredients.setItem(i, placed[i]);
		}
	}

	private static int emptySlot(ItemStack[] placed, int from) {
		for (int i = from; i < placed.length; i++) {
			if (placed[i].isEmpty()) {
				return i;
			}
		}
		return -1;
	}

	/** Server: ticks between two applied layout packets (a spam guard; the last one always lands). */
	static final int LAYOUT_INTERVAL = 4;
	private List<Item> pendingLayout;
	/** Not Long.MIN_VALUE: {@code now - MIN_VALUE} overflows negative, so the first layout would never apply. */
	private long lastLayoutTick = -LAYOUT_INTERVAL;

	/**
	 * Server, from the layout packet: an implausible layout is dropped; a valid one applies now, or at most every
	 * {@link #LAYOUT_INTERVAL} ticks (the latest pending one wins, applied in {@link #broadcastChanges}).
	 */
	public void requestLayout(List<Item> items, HolderLookup.Provider registries) {
		if (items.size() > INGREDIENT_SLOTS || items.equals(layoutItems)) {
			pendingLayout = null;
			return;
		}
		Set<String> keys = new HashSet<>();
		for (Item item : items) {
			Optional<TunerBill.Accepts> accepts = TunerBill.accepts(item, registries);
			if (accepts.isEmpty() || !keys.add(accepts.get().key())) {
				return;
			}
		}
		pendingLayout = List.copyOf(items);
		applyPendingLayout();
	}

	private void applyPendingLayout() {
		long now = player.level().getGameTime();
		if (pendingLayout != null && (now - lastLayoutTick >= LAYOUT_INTERVAL || now < lastLayoutTick)) {
			lastLayoutTick = now;
			List<Item> items = pendingLayout;
			pendingLayout = null;
			setLayout(items, player.registryAccess());
		}
	}

	@Override
	public void broadcastChanges() {
		if (!player.level().isClientSide()) {
			applyPendingLayout();
		}
		super.broadcastChanges();
	}

	/** The tuner's level and position (empty for a menu not bound to a block). */
	public Optional<Level> level() {
		return access.evaluate((level, pos) -> level);
	}

	public Optional<BlockPos> pos() {
		return access.evaluate((level, pos) -> pos);
	}

	/** Ignores clicks on slots the Advanced page hides (a hacked or stale client can't use them). */
	@Override
	public void clicked(int slotId, int button, net.minecraft.world.inventory.ContainerInput input, Player player) {
		if (slotId >= 0 && slotId < INVENTORY_START && !slots.get(slotId).isActive()) {
			return;
		}
		super.clicked(slotId, button, input, player);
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
		} else if (isDust(stack) && moveItemStackTo(stack, DUST_SLOT, DUST_SLOT + 1, false)) {
			// moved into the dust slot
		} else if (moveItemStackTo(stack, INGREDIENT_START, INGREDIENT_START + layout.size(), false)) {
			// moved into its bill row's slot (mayPlace picks the row)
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

	@Override
	public boolean stillValid(Player player) {
		return stillValid(access, player, DustTuners.BLOCK.get());
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		access.execute((level, pos) -> {
			clearContainer(player, slots2);
			clearContainer(player, ingredients);
		});
	}
}
