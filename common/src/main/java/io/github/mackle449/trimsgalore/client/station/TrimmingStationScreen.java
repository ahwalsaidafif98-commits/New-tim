package io.github.mackle449.trimsgalore.client.station;

import io.github.mackle449.trimsgalore.platform.ClientServices;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.mackle449.trimsgalore.client.GuiMemory;
import io.github.mackle449.trimsgalore.client.ArmorSets;
import io.github.mackle449.trimsgalore.client.IconPicker;
import io.github.mackle449.trimsgalore.client.DesignPage;
import io.github.mackle449.trimsgalore.client.JournalDusts;
import io.github.mackle449.trimsgalore.client.PreviewMaterials;
import io.github.mackle449.trimsgalore.client.PreviewStand;
import io.github.mackle449.trimsgalore.client.PreviewViewer;
import io.github.mackle449.trimsgalore.client.UiSounds;
import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver;
import io.github.mackle449.trimsgalore.client.render.design.DesignShader;
import io.github.mackle449.trimsgalore.client.tuner.TunerClient;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevels;
import io.github.mackle449.trimsgalore.recipe.DustTrimRecipe;
import io.github.mackle449.trimsgalore.journal.JournalEntry;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.tuner.DustTuner;
import io.github.mackle449.trimsgalore.tuner.TunerSettings;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.journal.Journal;
import io.github.mackle449.trimsgalore.journal.JournalData;
import io.github.mackle449.trimsgalore.station.TrimmingStationMenu;
import io.github.mackle449.trimsgalore.station.WriteDesignPayload;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.PieceRegions.Region;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;

/**
 * The trimming station's flat editor. All editing state lives in {@link DesignEditor}; this class lays the current
 * piece's {@link Region}s out as a net at their sheet positions, turns mouse input into paints, shows a live shaded
 * preview ({@link DesignShader} + a preview material's palette, never stored) and sends the Write packet.
 *
 * <p>Layout (screen-relative, {@link #imageWidth} x {@link #imageHeight}): piece tabs and name field on top, the net
 * under them on the left ({@link #NET_X}, {@link #NET_Y}), the shade picker and undo row below it, and on the right
 * the preview, material button, the menu's input and output slots, the Write button, the status line and, in the
 * free column beside the inventory, the controls help. Left mouse draws, right mouse erases, dragging paints.
 * The net and the preview are both colored with the preview material's palette and drawn over a vanilla armor sheet (the {@link #ARMORS} button picks which), so the
 * player sees the armor they are drawing on; the sheet is read from the client's resources, never shipped.
 *
 * <p>A written template appearing in the input slot loads its design into the editor (loading consumes nothing); Write
 * is enabled only with a blank or written template in the input (a written one is rewritten), an empty output and a
 * drawing the server would accept.
 *
 * <p>The load popup has two pages ({@link DesignPage}, remembered per session): every registered trim pattern ({@link VanillaDesigns}), and the journal's saved designs;
 * loading replaces only the ticked pieces and consumes nothing.
 *
 * <p>"3D: On" opens a panel to the right of the GUI ({@link PreviewViewer}): an armor stand wearing only the selected
 * tab's piece of the selected armor with its part of the unsaved design (preview material palette, never stored or
 * sent), and the texel under the net's hover cell outlined on the model. The GUI moves left so both fit; a window too narrow lays the panel over
 * the screen's right edge instead. Panel clicks never reach the net or the slots.
 */
public class TrimmingStationScreen extends AbstractContainerScreen<TrimmingStationMenu> {
	private static final int WIDTH = 304;
	private static final int HEIGHT = 240;

	private static final int NET_X = 8;
	private static final int NET_Y = 38;
	private static final int NET_W = 200;
	private static final int NET_H = 80;
	private static final int NET_SCALE = 5;

	private static final int PREVIEW_X = 216;
	private static final int PREVIEW_Y = 38;
	private static final int PREVIEW_W = 80;
	/** Grown into the room the material button left (the picker buttons live in the 3D panel now). */
	private static final int PREVIEW_H = 56;
	private static final int PREVIEW_SCALE = 2;

	/** Top of the controls help: right column below the status line (whose longest text wraps to 4 lines). */
	private static final int HELP_Y = 184;

	private static final int SWATCH_X = 80;
	private static final int SWATCH_Y = 121;
	private static final int SWATCH_SIZE = 12;
	private static final int SWATCH_STEP = 14;

	/** The load popup over the net: header, the piece tick boxes, then {@link #POPUP_ROWS} rows of two design buttons. */
	private static final int POPUP_X = 8;
	private static final int POPUP_Y = 36;
	private static final int POPUP_W = 200;
	private static final int POPUP_H = 113;
	private static final int POPUP_TICKS_DY = 15;
	private static final int POPUP_LIST_DY = 32;
	private static final int POPUP_ROWS = 4;
	/** A column: the icon cell, then the button; two columns fit left of the scrollbar. */
	private static final int POPUP_COLUMN = 95;
	private static final int POPUP_BUTTON_W = POPUP_COLUMN - LoadPopupWidgets.DesignButton.ICON_SPACE - 2;
	private static final int POPUP_BUTTON_H = 16;
	private static final int POPUP_SWITCH_DY = POPUP_LIST_DY + POPUP_ROWS * POPUP_BUTTON_H + 2;

	private static final int PANEL = 0xFFC6C6C6;
	private static final int PANEL_LIGHT = 0xFFFFFFFF;
	private static final int PANEL_DARK = 0xFF555555;
	private static final int CHECKER_A = 0xFF4A4A52;
	private static final int CHECKER_B = 0xFF42424A;
	private static final int PIN_MARK = 0xFFFFAA00;
	private static final int TEXT_DARK = 0xFF404040;
	private static final int TEXT_GRAY = 0xFF606060;

	private static final String[] PIECE_KEYS = {"head", "chest", "legs", "feet"};
	/** Armor sheets shown under the drawing: the equipment textures (layer 1) and leggings (layer 2). */
	private static final List<String> ARMORS = DesignEditor.ARMORS;
	/** Vanilla's undyed leather color, tinting the leather sheet. */
	private static final int LEATHER_TINT = 0xFFA06540;
	private static final int SHEET_W = 64;
	private static final int SHEET_H = 32;

	private final DesignEditor editor = new DesignEditor();
	private final Button[] tabs = new Button[DesignEditor.PIECES.length];
	private Button advancedButton;
	private Button undoButton;
	private Button redoButton;
	private Button clearButton;
	private Button writeButton;
	private Button journalButton;
	/** The shared 3D panel; its open and walk state are remembered per session in {@link GuiMemory.Station}. */
	private final PreviewViewer viewer = new PreviewViewer();
	/** The net cell under the mouse this frame (null = none), read by {@link #outline}. */
	private int[] hoverCell;
	private final PreviewViewer.Overlay outline = (g, view) -> {
		if (hoverCell != null) {
			StationOutline.draw(g, view, hoverCell);
		}
	};
	private final LoadPopupWidgets.DesignButton[] popupButtons = new LoadPopupWidgets.DesignButton[POPUP_ROWS * 2];
	private final LoadPopupWidgets.TickBox[] tickBoxes = new LoadPopupWidgets.TickBox[DesignEditor.PIECES.length];
	/** The pieces a load replaces: all of them at first, kept while this screen is open. */
	private final Set<EquipmentSlot> loadPieces = EnumSet.copyOf(List.of(DesignEditor.PIECES));
	private boolean popupOpen;
	/** The load popup's top-left (screen coordinates), at its fixed spot ({@link #layoutPopup}). */
	private int popupX;
	private int popupY;
	private final int[] tickDx = new int[DesignEditor.PIECES.length];
	/** Which list the popup shows (remembered per session). */
	private DesignPage designPage = GuiMemory.designPage(true);
	private Button pageButton;
	/** The registered trim patterns in registry order, listed after the saved designs (read when the popup opens). */
	private List<Holder.Reference<TrimPattern>> patterns = List.of();
	/** Rows scrolled off the top of the popup (mouse wheel). */
	private int popupScroll;
	private EditBox nameBox;

	/** The shared icon picker (material / dust / style tabs, or the armor list); at most one is open. */
	private final IconPicker picker = new IconPicker();
	private enum PickerKind {
		MATERIAL, ARMOR
	}
	private PickerKind pickerKind;
	private int materialTab;
	/** The picker popup's size (the viewer places it by the 3D panel): the tabbed material picker needs about 200 px for its tab row. */
	private static final int PICKER_W = 200;
	private static final int PICKER_H = 113;
	/** The preview's color source: a vanilla trim material, or (when {@link #dust} is not empty) a dust used as it would apply. */
	private ResourceKey<TrimMaterial> material = TrimMaterials.GOLD;
	private ItemStack dust = ItemStack.EMPTY;
	private Component dustName = Component.empty();
	/** What the preview wears, resolved from the choice above (null = recompute). */
	private Look look;
	private int lookVersion;
	private int armorIndex;
	private Optional<TrimPalette> palette = Optional.empty();
	private boolean paletteResolved;

	/** Shaded grayscale of each layer (alpha 0 = empty), rebuilt when {@link DesignEditor#version()} changes. */
	private int[] shaded1 = new int[Cells.COUNT];
	private int[] shaded2 = new int[Cells.COUNT];
	private int shadedVersion = -1;
	private boolean designValid;

	/** The design last loaded from a written template in the input (null while the input has none). */
	private TrimDesign loadedFromInput;
	/** The GUI memory is applied once per screen (a resize re-runs init and keeps the live editor). */
	private boolean memoryRestored;

	private int dragButton = -1;
	private double lastMouseX;
	private double lastMouseY;

	public TrimmingStationScreen(TrimmingStationMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
		titleLabelX = 8;
		titleLabelY = 6;
		inventoryLabelX = TrimmingStationMenu.INVENTORY_X;
		inventoryLabelY = TrimmingStationMenu.INVENTORY_Y - 10;
		viewer.setOpen(GuiMemory.station().map(GuiMemory.Station::view3d).orElse(false));
		viewer.setWalking(GuiMemory.station().map(GuiMemory.Station::walk).orElse(false));
	}

	@Override
	protected void init() {
		super.init();
		leftPos = viewer.init(width, leftPos, imageWidth, topPos, imageHeight, this::addWidget);
		// The picker buttons live in the 3D well's bottom corners: armor left, preview material right (hidden with the panel).
		viewer.corners(
			new PreviewViewer.Corner(() -> armorIcon(armor()),
				() -> Component.translatable("screen.trimsgalore.station.armor_button", armorName(armor())), this::pickArmor),
			new PreviewViewer.Corner(() -> dust.isEmpty() ? new ItemStack(PreviewMaterials.icon(material)) : dust,
				() -> Component.translatable("screen.trimsgalore.station.preview", previewName()), this::pickMaterial));
		for (int i = 0; i < tabs.length; i++) {
			EquipmentSlot piece = DesignEditor.PIECES[i];
			tabs[i] = addRenderableWidget(Button.builder(pieceName(PIECE_KEYS[i]),
				b -> {
				editor.setPiece(piece);
				if (!DesignEditor.armorOk(armor(), piece)) {
					armorIndex = 0;
				}
			}).bounds(leftPos + 8 + i * 46, topPos + 20, 44, 14).build());
		}
		nameBox = addRenderableWidget(new EditBox(font, leftPos + 120, topPos + 4, 92, 14, Component.translatable("screen.trimsgalore.station.name")));
		nameBox.setHint(Component.translatable("screen.trimsgalore.station.name"));
		nameBox.setMaxLength(TrimDesign.MAX_NAME_LENGTH);
		nameBox.setValue(editor.name().orElse(""));
		nameBox.setResponder(editor::setName);
		if (!memoryRestored) {
			memoryRestored = true;
			// A written template in the input wins (containerTick loads it); the memory only fills an otherwise empty editor.
			if (!menu.getInput().is(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get())) {
				GuiMemory.station().ifPresent(m -> {
					editor.restore(m.editor());
					nameBox.setValue(m.name());
					m.preview().ifPresent(this::restorePreview);
				});
			}
		}

		advancedButton = addRenderableWidget(Button.builder(Component.empty(), b -> editor.setAdvanced(!editor.advanced()))
			.bounds(leftPos + 8, topPos + 121, 66, 12)
			.tooltip(Tooltip.create(Component.translatable("screen.trimsgalore.station.advanced.tooltip"))).build());
		undoButton = addRenderableWidget(Button.builder(Component.translatable("screen.trimsgalore.station.undo"), b -> editor.undo())
			.bounds(leftPos + 8, topPos + 135, 40, 12).build());
		redoButton = addRenderableWidget(Button.builder(Component.translatable("screen.trimsgalore.station.redo"), b -> editor.redo())
			.bounds(leftPos + 52, topPos + 135, 40, 12).build());
		clearButton = addRenderableWidget(Button.builder(Component.translatable("screen.trimsgalore.station.clear"), b -> editor.clearPiece())
			.bounds(leftPos + 96, topPos + 135, 40, 12).build());
		writeButton = addRenderableWidget(Button.builder(Component.translatable("screen.trimsgalore.station.write"), b -> write())
			.bounds(leftPos + PREVIEW_X, topPos + 118, PREVIEW_W, 14).build());
		journalButton = addRenderableWidget(Button.builder(Component.translatable("screen.trimsgalore.station.journal"), b -> toggleJournal())
			.bounds(leftPos + PREVIEW_X, topPos + 21, PREVIEW_W, 12).build());
		addRenderableWidget(viewer.toggleButton(this::rebuildWidgets));
		int tickGap = POPUP_W - 8;
		for (String key : PIECE_KEYS) {
			tickGap -= LoadPopupWidgets.TickBox.width(pieceName(key));
		}
		tickGap /= PIECE_KEYS.length - 1;
		int tickX = 4;
		for (int i = 0; i < tickBoxes.length; i++) {
			EquipmentSlot piece = DesignEditor.PIECES[i];
			tickBoxes[i] = addRenderableWidget(new LoadPopupWidgets.TickBox(0, 0, pieceName(PIECE_KEYS[i]),
				() -> loadPieces.contains(piece), () -> {
				if (!loadPieces.remove(piece)) {
					loadPieces.add(piece);
				}
			}));
			tickDx[i] = tickX;
			tickX += tickBoxes[i].getWidth() + tickGap;
		}
		for (int i = 0; i < popupButtons.length; i++) {
			int slot = i;
			popupButtons[i] = addRenderableWidget(new LoadPopupWidgets.DesignButton(
				0, 0,
				POPUP_BUTTON_W, POPUP_BUTTON_H, b -> loadEntry(popupScroll * 2 + slot)));
		}
		pageButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
			designPage = designPage.other();
			GuiMemory.rememberDesignPage(true, designPage);
			popupScroll = 0;
		}).bounds(0, 0, POPUP_W - 8, 14).build());
		layoutPopup();
		syncWidgets();
	}

	/** Puts the load popup at its fixed spot over the net (POPUP_X / POPUP_Y from the panel corner) and moves its widgets with it. */
	private void layoutPopup() {
		popupX = leftPos + POPUP_X;
		popupY = topPos + POPUP_Y;
		for (int i = 0; i < tickBoxes.length; i++) {
			tickBoxes[i].setPosition(popupX + tickDx[i], popupY + POPUP_TICKS_DY);
		}
		for (int i = 0; i < popupButtons.length; i++) {
			popupButtons[i].setPosition(popupX + 4 + (i % 2) * POPUP_COLUMN + LoadPopupWidgets.DesignButton.ICON_SPACE, popupY + POPUP_LIST_DY + (i / 2) * POPUP_BUTTON_H);
		}
		pageButton.setPosition(popupX + 4, popupY + POPUP_SWITCH_DY);
	}

	private static Component pieceName(String key) {
		return Component.translatable("screen.trimsgalore.station.piece." + key);
	}

	/** Shows or hides the load popup (the journal's design list, synced to the player, then the trim patterns). */
	private void toggleJournal() {
		picker.close();
		popupOpen = !popupOpen;
		popupScroll = 0;
		if (popupOpen) {
			layoutPopup();
			patterns = minecraft.level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).listElements().toList();
		}
	}

	private List<TrimDesign> saved() {
		return Journal.data(minecraft.player).designs();
	}

	/** The entries of the page shown: saved designs (journal page) or the registered patterns (vanilla page). */
	private int entryCount() {
		return designPage == DesignPage.JOURNAL ? saved().size() : patterns.size();
	}

	/** Loads entry {@code index} of the page shown (a saved design or a pattern) onto the ticked pieces and closes the popup. */
	private void loadEntry(int index) {
		if (index < 0 || index >= entryCount() || loadPieces.isEmpty()) {
			return;
		}
		Optional<TrimDesign> design = designPage == DesignPage.JOURNAL
			? Optional.of(saved().get(index))
			: VanillaDesigns.load(minecraft.getResourceManager(), patterns.get(index).value());
		design.ifPresent(d -> {
			editor.load(d, loadPieces);
			// The box's responder hands its text to the editor; a partial load leaves the typed name alone.
			if (loadPieces.size() == DesignEditor.PIECES.length) {
				nameBox.setValue(d.name().orElse(""));
			}
			popupOpen = false;
		});
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		if (picker.mouseScrolled(mx, my, scrollY)) {
			return true;
		}
		if (viewer.mouseScrolled(mx, my, scrollY)) {
			return true;
		}
		if (popupOpen) {
			int rows = (entryCount() + 1) / 2;
			popupScroll = Math.max(0, Math.min(popupScroll - (int) Math.signum(scrollY), Math.max(0, rows - POPUP_ROWS)));
			return true;
		}
		return super.mouseScrolled(mx, my, scrollX, scrollY);
	}

	// ---- test hooks (client GameTests drive the real mouse handlers through these positions) --------------

	/** Test hook: the editor, for assertions. */
	public DesignEditor designEditor() {
		return editor;
	}

	/** Test hook: screen position of the center of net cell ({@code layer}, {@code x}, {@code y}) of the current piece. */
	public double[] netCellCenter(int layer, int x, int y) {
		int[] b = bounds();
		for (Region r : editor.regions()) {
			if (r.layer() == layer && x >= r.x() && x < r.x() + r.w() && y >= r.y() && y < r.y() + r.h()) {
				return new double[] {
					leftPos + netPos(NET_X, NET_W, b[2], NET_SCALE, x, b[0]) + NET_SCALE / 2.0,
					topPos + netPos(NET_Y, NET_H, b[3], NET_SCALE, y, b[1]) + NET_SCALE / 2.0};
			}
		}
		throw new IllegalArgumentException("cell not on the current net: " + layer + " " + x + " " + y);
	}

	/** Test hook: screen position of the center of shade swatch {@code shade}. */
	public double[] swatchCenter(int shade) {
		return new double[] {leftPos + SWATCH_X + shade * SWATCH_STEP + SWATCH_SIZE / 2.0, topPos + SWATCH_Y + SWATCH_SIZE / 2.0};
	}

	/** Test hook: the net well as {left, top, width, height} in screen coordinates. */
	public int[] netRect() {
		return new int[] {leftPos + NET_X, topPos + NET_Y, NET_W, NET_H};
	}

	/** Test hook: screen position of the center of the armor corner button (shown while the 3D panel is open). */
	public double[] armorButtonCenter() {
		int[] box = viewer.cornerBox(false);
		return new double[] {box[0] + box[2] / 2.0, box[1] + box[3] / 2.0};
	}

	/** Test hook: screen position of the center of entry {@code i} of the open picker. */
	public double[] pickerCellCenter(int i) {
		return picker.cellCenter(i);
	}

	// ---- state ------------------------------------------------------------------------------------------

	private String armor() {
		return ARMORS.get(armorIndex);
	}

	// ---- preview pickers --------------------------------------------------------------------------------

	/** What the preview wears: a palette source with a style, glow and style settings (as smithing would make it). */
	private record Look(PaletteSource palette, Optional<Holder<TrimStyle>> style, boolean glow, Optional<StyleParams> params) {
	}

	private HolderLookup.Provider registries() {
		return minecraft.level.registryAccess();
	}

	private Optional<Holder<TrimStyle>> styleHolder(Identifier id) {
		return registries().lookupOrThrow(TrimStyle.KEY).get(ResourceKey.create(TrimStyle.KEY, id)).map(h -> (Holder<TrimStyle>) h);
	}

	/** The preview's look from the choice (a material's palette, or a dust as it applies), with a picked style on top; null if unreadable. */
	private Look look() {
		if (look == null) {
			Look base = null;
			if (!dust.isEmpty()) {
				base = DustTrimRecipe.dustTrim(dust, new PatternSource.Design(editor.design()))
					.map(t -> new Look(t.palette(), t.style(), t.glow(), t.styleParams())).orElse(null);
				if (base == null) {
					dust = ItemStack.EMPTY; // not a usable dust any more: back to the material
				}
			}
			if (base == null) {
				base = registries().lookupOrThrow(Registries.TRIM_MATERIAL).get(material)
					.map(h -> new Look(new PaletteSource.Ref(h.value().paletteId()), Optional.empty(), false, Optional.empty())).orElse(null);
			}
			look = base;
		}
		return look;
	}

	private void changed() {
		look = null;
		lookVersion++;
		paletteResolved = false;
	}

	private void openPicker(PickerKind kind, boolean rightCorner, int startTab, List<IconPicker.Tab> tabs) {
		popupOpen = false; // one popup at a time
		pickerKind = kind;
		picker.open(viewer.cornerBox(rightCorner), PICKER_W, PICKER_H, startTab, tabs, List.of());
	}

	private boolean toggling(PickerKind kind) {
		if (picker.isOpen() && pickerKind == kind) {
			picker.close();
			return true;
		}
		return false;
	}

	/** The material button: tabs of materials and journal dusts (the player's saved custom dusts). */
	private void pickMaterial() {
		if (toggling(PickerKind.MATERIAL)) {
			return;
		}
		List<IconPicker.Tab> tabs = new ArrayList<>();
		List<IconPicker.Entry> materials = new ArrayList<>();
		for (ResourceKey<TrimMaterial> key : PreviewMaterials.ALL) {
			materials.add(new IconPicker.Entry(new ItemStack(PreviewMaterials.icon(key)),
				Component.translatable(key.identifier().toLanguageKey("trim_material")), () -> chooseMaterial(key)));
		}
		tabs.add(new IconPicker.Tab(Component.translatable("screen.trimsgalore.station.tab.materials"), materials));
		tabs.add(new IconPicker.Tab(Component.translatable("screen.trimsgalore.station.tab.journal"), journalDusts()));
		openPicker(PickerKind.MATERIAL, true, materialTab, tabs);
	}

	private void chooseMaterial(ResourceKey<TrimMaterial> key) {
		materialTab = 0;
		material = key;
		dust = ItemStack.EMPTY;
		changed();
	}

	private void chooseDust(ItemStack stack, Component name, int tab) {
		materialTab = tab;
		dust = stack.copyWithCount(1);
		dustName = name;
		changed();
	}

	/** The journal's saved dusts (the attachment is synced to the player), each shown as the dust it saved. */
	private List<IconPicker.Entry> journalDusts() {
		List<IconPicker.Entry> out = new ArrayList<>();
		for (JournalEntry entry : Journal.data(minecraft.player).entries()) {
			ItemStack stack = JournalDusts.stack(entry, this::styleHolder);
			Component name = Component.literal(entry.name());
			out.add(new IconPicker.Entry(stack, name, () -> chooseDust(stack, name, 1)));
		}
		return out;
	}

	/** The armor button: every armor set (the turtle only for the helmet, as before). */
	private void pickArmor() {
		if (toggling(PickerKind.ARMOR)) {
			return;
		}
		List<IconPicker.Entry> entries = new ArrayList<>();
		for (int i = 0; i < ARMORS.size(); i++) {
			int index = i;
			if (DesignEditor.armorOk(ARMORS.get(i), editor.piece())) {
				entries.add(new IconPicker.Entry(armorIcon(ARMORS.get(i)), armorName(ARMORS.get(i)), () -> armorIndex = index));
			}
		}
		openPicker(PickerKind.ARMOR, false, 0, List.of(new IconPicker.Tab(Component.empty(), entries)));
	}

	/** The set's chestplate (the turtle has a helmet only). */
	private static ItemStack armorIcon(String name) {
		Item[] set = ArmorSets.items(name);
		return new ItemStack(set[1] != null ? set[1] : set[0]);
	}

	private static Component armorName(String name) {
		return Component.translatable("screen.trimsgalore.station.armor." + name);
	}

	private void restorePreview(GuiMemory.Preview m) {
		material = PreviewMaterials.ALL.stream().filter(k -> k.identifier().equals(m.material())).findFirst().orElse(TrimMaterials.GOLD);
		dust = m.dust();
		dustName = Component.literal(m.dustName());
		materialTab = m.tab();
		int armor = ARMORS.indexOf(m.armor());
		armorIndex = armor >= 0 && DesignEditor.armorOk(ARMORS.get(armor), editor.piece()) ? armor : 0;
		changed();
	}

	private GuiMemory.Preview previewMemory() {
		return new GuiMemory.Preview(material.identifier(), dust, dustName.getString(), materialTab, armor());
	}

	/** The armor's texture for a design layer (1 = outer armor, 2 = leggings) and a file name ({@code turtle_scute}). */
	private static Identifier armorSheet(String name, int layer) {
		String folder = layer == 2 ? "humanoid_leggings/" : "humanoid/";
		return Identifier.withDefaultNamespace("textures/entity/equipment/" + folder + name + ".png");
	}

	/** Draws region {@code r} of the current armor sheet at screen ({@code x}, {@code y}), {@code scale} px per texel. */
	private void drawArmor(GuiGraphicsExtractor g, Region r, int x, int y, int scale) {
		String armor = armor();
		boolean leather = "leather".equals(armor);
		String name = "turtle".equals(armor) ? "turtle_scute" : armor;
		g.blit(RenderPipelines.GUI_TEXTURED, armorSheet(name, r.layer()), x, y, r.x(), r.y(), r.w() * scale, r.h() * scale,
			r.w(), r.h(), SHEET_W, SHEET_H, leather ? LEATHER_TINT : 0xFFFFFFFF);
		if (leather) {
			g.blit(RenderPipelines.GUI_TEXTURED, armorSheet("leather_overlay", r.layer()), x, y, r.x(), r.y(), r.w() * scale, r.h() * scale,
				r.w(), r.h(), SHEET_W, SHEET_H);
		}
	}

	private Optional<TrimPalette> palette() {
		if (!paletteResolved) {
			Look l = dust.isEmpty() ? null : look();
			palette = l != null ? TunerClient.colors(l.palette(), l.style())
				: BlendPaletteResolver.resolve(DustComposition.of(material), Optional.empty());
			paletteResolved = true;
		}
		return palette;
	}

	/** Color of palette shade 0-7 in the preview material (the key gray if the palette is not available). */
	private int shadeColor(int shade) {
		return palette().map(p -> 0xFF000000 | p.color(shade)).orElseGet(() -> DesignShader.argb(shade));
	}

	private void refreshShading() {
		if (shadedVersion != editor.version()) {
			shaded1 = DesignShader.shade(editor.layer(1), 1);
			shaded2 = DesignShader.shade(editor.layer(2), 2);
			designValid = editor.design().validate().isSuccess();
			shadedVersion = editor.version();
		}
	}

	private int[] shaded(int layer) {
		return layer == 1 ? shaded1 : shaded2;
	}

	private enum Status {
		READY("ready"), REWRITE("rewrite"), NO_INPUT("no_input"), TAKE_OUTPUT("take_output"), EMPTY("empty");

		final String key;

		Status(String key) {
			this.key = key;
		}
	}

	private Status status() {
		ItemStack input = menu.getInput();
		if (!menu.getOutput().isEmpty()) {
			return Status.TAKE_OUTPUT;
		}
		if (input.isEmpty()) {
			return Status.NO_INPUT;
		}
		if (!designValid) {
			return Status.EMPTY;
		}
		return input.is(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()) ? Status.REWRITE : Status.READY;
	}

	private boolean canWrite() {
		Status status = status();
		return status == Status.READY || status == Status.REWRITE;
	}

	private void syncWidgets() {
		refreshShading();
		for (int i = 0; i < tabs.length; i++) {
			tabs[i].active = DesignEditor.PIECES[i] != editor.piece();
		}
		advancedButton.setMessage(Component.translatable("screen.trimsgalore.station." + (editor.advanced() ? "advanced.on" : "advanced.off")));
		// These lie under the popup.
		pageButton.visible = popupOpen;
		pageButton.setMessage(designPage.switchLabel());
		advancedButton.visible = !popupOpen;
		undoButton.visible = !popupOpen;
		redoButton.visible = !popupOpen;
		clearButton.visible = !popupOpen;
		if (!viewer.open()) {
			picker.close(); // the picker buttons live in the 3D panel
		}
		undoButton.active = editor.canUndo();
		redoButton.active = editor.canRedo();
		writeButton.active = canWrite();
		viewer.sync();
		for (LoadPopupWidgets.TickBox box : tickBoxes) {
			box.visible = popupOpen;
		}
		List<TrimDesign> designs = saved();
		for (int i = 0; i < popupButtons.length; i++) {
			int index = popupScroll * 2 + i;
			popupButtons[i].visible = popupOpen && index < entryCount();
			popupButtons[i].active = popupButtons[i].visible && !loadPieces.isEmpty();
			if (!popupButtons[i].visible) {
				continue;
			}
			if (designPage == DesignPage.JOURNAL) {
				popupButtons[i].setMessage(Component.literal(designs.get(index).name().orElse("")));
				popupButtons[i].setIcon(new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()));
			} else {
				Holder.Reference<TrimPattern> pattern = patterns.get(index);
				popupButtons[i].setMessage(pattern.value().description());
				popupButtons[i].setIcon(BuiltInRegistries.ITEM.getOptional(VanillaDesigns.templateItemId(pattern.key().identifier()))
					.map(ItemStack::new).orElse(ItemStack.EMPTY));
			}
		}
	}

	/** The button's label: the chosen material or dust. */
	private Component previewName() {
		return dust.isEmpty() ? Component.translatable(material.identifier().toLanguageKey("trim_material")) : dustName;
	}

	/** Loads the design of a written template that has just appeared in the input. */
	@Override
	protected void containerTick() {
		ItemStack input = menu.getInput();
		TrimDesign design = input.is(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get())
			? input.get(TrimsGaloreComponents.DESIGN.get()) : null;
		if (design == null) {
			loadedFromInput = null;
		} else if (!design.equals(loadedFromInput)) {
			loadedFromInput = design;
			editor.load(design);
			nameBox.setValue(design.name().orElse(""));
		}
	}

	private void write() {
		if (canWrite()) {
			ClientServices.NETWORK.sendToServer(new WriteDesignPayload(editor.design()));
		}
	}

	// ---- net layout -------------------------------------------------------------------------------------

	/** Left, top, width and height (in cells) of the current piece's net: the bounding box of its regions. */
	private int[] bounds() {
		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int maxX = 0;
		int maxY = 0;
		for (Region r : editor.regions()) {
			minX = Math.min(minX, r.x());
			minY = Math.min(minY, r.y());
			maxX = Math.max(maxX, r.x() + r.w());
			maxY = Math.max(maxY, r.y() + r.h());
		}
		return new int[] {minX, minY, maxX - minX, maxY - minY};
	}

	/** Screen x of sheet column {@code x} in a net drawn at {@code scale} inside the box starting at {@code boxX}. */
	private static int netPos(int boxStart, int boxSize, int cells, int scale, int cell, int cellMin) {
		return boxStart + (boxSize - cells * scale) / 2 + (cell - cellMin) * scale;
	}

	/** The editor cell under a screen position: {layer, x, y}, or null if it is not on one of the net's regions. */
	private int[] cellAt(double mx, double my) {
		if (popupOpen || picker.isOpen() || viewer.inPanel(mx, my)) {
			return null;
		}
		int[] b = bounds();
		for (Region r : editor.regions()) {
			int rx = leftPos + netPos(NET_X, NET_W, b[2], NET_SCALE, r.x(), b[0]);
			int ry = topPos + netPos(NET_Y, NET_H, b[3], NET_SCALE, r.y(), b[1]);
			if (mx >= rx && my >= ry && mx < rx + r.w() * NET_SCALE && my < ry + r.h() * NET_SCALE) {
				return new int[] {r.layer(), r.x() + (int) ((mx - rx) / NET_SCALE), r.y() + (int) ((my - ry) / NET_SCALE)};
			}
		}
		return null;
	}

	// ---- input ------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int button = event.button();
		if (picker.mouseClicked(font, event.x(), event.y(), button == InputConstants.MOUSE_BUTTON_LEFT)) {
			return true;
		}
		if (viewer.mouseClicked(event, doubleClick)) {
			if (viewer.dragging()) {
				setFocused(null);
			}
			return true;
		}
		if (button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_RIGHT) { // 26.3: LEFT=1, RIGHT=3
			if (cellAt(event.x(), event.y()) != null) {
				dragButton = button;
				lastMouseX = event.x();
				lastMouseY = event.y();
				editor.beginStroke();
				paintBetween(event.x(), event.y(), event.x(), event.y());
				setFocused(null);
				return true;
			}
			int swatch = swatchAt(event.x(), event.y());
			if (swatch >= 0 && button == InputConstants.MOUSE_BUTTON_LEFT) {
				UiSounds.click();
				editor.setShade(swatch);
				editor.setAdvanced(true);
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (viewer.mouseDragged(dx, dy)) {
			return true;
		}
		if (dragButton >= 0) {
			paintBetween(lastMouseX, lastMouseY, event.x(), event.y());
			lastMouseX = event.x();
			lastMouseY = event.y();
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (viewer.mouseReleased()) {
			return true;
		}
		if (dragButton >= 0) {
			editor.endStroke();
			dragButton = -1;
			return true;
		}
		return super.mouseReleased(event);
	}

	/** The panel counts as inside the GUI, so a click there never drops the carried stack. */
	@Override
	protected boolean hasClickedOutside(double mx, double my, int xo, int yo) {
		return super.hasClickedOutside(mx, my, xo, yo) && !viewer.inPanel(mx, my);
	}

	/** Paints every cell along the segment (a fast drag would otherwise skip cells). */
	private void paintBetween(double x0, double y0, double x1, double y1) {
		double distance = Math.hypot(x1 - x0, y1 - y0);
		int steps = Math.max(1, (int) Math.ceil(distance / (NET_SCALE / 2.0)));
		for (int i = 0; i <= steps; i++) {
			double t = (double) i / steps;
			int[] cell = cellAt(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t);
			if (cell != null) {
				editor.paint(cell[0], cell[1], cell[2], dragButton == InputConstants.MOUSE_BUTTON_RIGHT);
			}
		}
	}

	private int swatchAt(double mx, double my) {
		if (popupOpen || picker.isOpen() || viewer.inPanel(mx, my)) {
			return -1;
		}
		for (int i = 0; i < 8; i++) {
			int sx = leftPos + SWATCH_X + i * SWATCH_STEP;
			int sy = topPos + SWATCH_Y;
			if (mx >= sx && my >= sy && mx < sx + SWATCH_SIZE && my < sy + SWATCH_SIZE) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isEscape()) {
			if (picker.escape()) {
				return true;
			}
			minecraft.player.closeContainer();
			return true;
		}
		if (!nameBox.isFocused() && event.hasControlDown()) {
			if (event.key() == InputConstants.KEY_Z) {
				if (event.hasShiftDown()) {
					editor.redo();
				} else {
					editor.undo();
				}
				return true;
			}
			if (event.key() == InputConstants.KEY_Y) {
				editor.redo();
				return true;
			}
		}
		// Typing in the name box must not trigger inventory keys.
		return nameBox.keyPressed(event) || nameBox.canConsumeInput() || super.keyPressed(event);
	}

	@Override
	public void removed() {
		editor.endStroke();
		GuiMemory.rememberStation(
			new GuiMemory.Station(editor.memory(), nameBox.getValue(), viewer.open(), viewer.walking(), Optional.of(previewMemory())));
		super.removed();
	}

	// ---- drawing ----------------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		syncWidgets();
		drawPanel(g);
		drawNet(g, mouseX, mouseY);
		drawSwatches(g);
		drawPreview(g);
		drawSlots(g);
		if (popupOpen) {
			drawPopup(g); // after the swatches it covers; its buttons are widgets, which draw after the background
		}
		g.textWithWordWrap(font, Component.translatable("screen.trimsgalore.station.status." + status().key),
			leftPos + PREVIEW_X, topPos + 136, PREVIEW_W, TEXT_GRAY, false);
		g.textWithWordWrap(font, Component.translatable("screen.trimsgalore.station.help"),
			leftPos + PREVIEW_X, topPos + HELP_Y, PREVIEW_W, TEXT_GRAY, false);
		if (viewer.open() && !viewer.overlays()) {
			drawView(g, mouseX, mouseY, partialTick);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		if (viewer.overlays()) {
			drawView(g, mouseX, mouseY, partialTick); // after the GUI it lies over
		}
		picker.extract(g, font, mouseX, mouseY);
	}

	/** The shared 3D panel, with the station's texel outline over the stand. */
	private void drawView(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		viewer.dress(List.of(editor.version(), lookVersion, armorIndex, editor.piece()), this::standPieces);
		hoverCell = cellAt(mouseX, mouseY);
		viewer.draw(g, mouseX, mouseY, partialTick, editor.piece(), outline);
	}

	/**
	 * The 3D stand's pieces: only the selected tab's piece of the selected armor (user, 2026-12-02: the other slots stay
	 * bare), wearing its part of the editor's design in the preview material's palette (as smithing would make it;
	 * built for the preview only, never stored or sent).
	 */
	private ItemStack[] standPieces() {
		Item[] set = ArmorSets.items(armor());
		TrimDesign design = editor.design();
		Look look = look();
		ItemStack[] pieces = new ItemStack[PreviewStand.PIECES.length];
		for (int i = 0; i < pieces.length; i++) {
			Item item = set[i];
			if (item == null || PreviewStand.PIECES[i] != editor.piece()) {
				pieces[i] = ItemStack.EMPTY;
				continue;
			}
			Optional<TrimDesign> part = design.partFor(PreviewStand.PIECES[i]);
			pieces[i] = part.isPresent() && look != null
				? PreviewStand.trimmed(item, new TrimsGaloreTrim(new PatternSource.Design(part.get()), look.palette(), look.style(), look.glow(), look.params()))
				: new ItemStack(item);
		}
		return pieces;
	}

	private void drawPanel(GuiGraphicsExtractor g) {
		g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_LIGHT);
		g.fill(leftPos + 1, topPos + 1, leftPos + imageWidth, topPos + imageHeight, PANEL_DARK);
		g.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, PANEL);
	}

	private void drawWell(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.fill(leftPos + x - 1, topPos + y - 1, leftPos + x + w + 1, topPos + y + h + 1, PANEL_DARK);
		g.fill(leftPos + x, topPos + y, leftPos + x + w + 1, topPos + y + h + 1, PANEL_LIGHT);
		g.fill(leftPos + x, topPos + y, leftPos + x + w, topPos + y + h, PreviewViewer.WELL);
	}

	private void drawNet(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		drawWell(g, NET_X, NET_Y, NET_W, NET_H);
		int[] b = bounds();
		for (Region r : editor.regions()) {
			int rx = leftPos + netPos(NET_X, NET_W, b[2], NET_SCALE, r.x(), b[0]);
			int ry = topPos + netPos(NET_Y, NET_H, b[3], NET_SCALE, r.y(), b[1]);
			int[] shaded = shaded(r.layer());
			for (int cy = 0; cy < r.h(); cy++) {
				for (int cx = 0; cx < r.w(); cx++) {
					int px = rx + cx * NET_SCALE;
					int py = ry + cy * NET_SCALE;
					g.fill(px, py, px + NET_SCALE, py + NET_SCALE, (cx + cy) % 2 == 0 ? CHECKER_A : CHECKER_B);
				}
			}
			drawArmor(g, r, rx, ry, NET_SCALE);
			for (int cy = 0; cy < r.h(); cy++) {
				for (int cx = 0; cx < r.w(); cx++) {
					int sx = r.x() + cx;
					int sy = r.y() + cy;
					int px = rx + cx * NET_SCALE;
					int py = ry + cy * NET_SCALE;
					int pixel = shaded[sy * Cells.WIDTH + sx];
					if ((pixel >>> 24) != 0) {
						int shade = Math.max(DesignShader.shadeOf(pixel & 0xFF), 0);
						g.fill(px, py, px + NET_SCALE, py + NET_SCALE, shadeColor(shade));
					}
					if (editor.cell(r.layer(), sx, sy) >= 2) {
						g.fill(px, py, px + 2, py + 2, PIN_MARK);
					}
				}
			}
			g.outline(rx - 1, ry - 1, r.w() * NET_SCALE + 2, r.h() * NET_SCALE + 2, 0xFF8A8A96);
		}
		int[] hover = cellAt(mouseX, mouseY);
		if (hover != null) {
			int px = leftPos + netPos(NET_X, NET_W, b[2], NET_SCALE, hover[1], b[0]);
			int py = topPos + netPos(NET_Y, NET_H, b[3], NET_SCALE, hover[2], b[1]);
			g.outline(px, py, NET_SCALE, NET_SCALE, 0xFFFFFFFF);
		}
	}

	private void drawPopup(GuiGraphicsExtractor g) {
		drawWell(g, popupX - leftPos, popupY - topPos, POPUP_W, POPUP_H);
		Component header = designPage == DesignPage.JOURNAL
			? Component.translatable("screen.trimsgalore.station.saved_designs", saved().size(), JournalData.MAX_DESIGNS)
			: Component.translatable("screen.trimsgalore.station.load_vanilla");
		g.text(font, header, popupX + 4, popupY + 3, 0xFFFFFFFF, false);
		if (entryCount() == 0) {
			g.text(font, Component.translatable("screen.trimsgalore.picker.empty"), popupX + 6, popupY + POPUP_LIST_DY + 4, 0xFFFFFFFF, false);
		}
		int rows = (entryCount() + 1) / 2;
		if (rows > POPUP_ROWS) { // the scrollbar exists only when the list overflows
			int sx = popupX + POPUP_W - 6;
			int y0 = popupY + POPUP_LIST_DY;
			int h = POPUP_ROWS * POPUP_BUTTON_H;
			int th = Math.max(8, h * POPUP_ROWS / rows);
			int ty = y0 + (h - th) * popupScroll / (rows - POPUP_ROWS);
			g.fill(sx, y0, sx + 4, y0 + h, 0xFF000000);
			g.fill(sx, ty, sx + 4, ty + th, 0xFF808080);
			g.fill(sx, ty, sx + 3, ty + th - 1, 0xFFC0C0C0);
		}
	}

	private void drawSwatches(GuiGraphicsExtractor g) {
		for (int i = 0; i < 8; i++) {
			int sx = leftPos + SWATCH_X + i * SWATCH_STEP;
			int sy = topPos + SWATCH_Y;
			boolean selected = editor.advanced() && editor.shade() == i;
			g.fill(sx - 1, sy - 1, sx + SWATCH_SIZE + 1, sy + SWATCH_SIZE + 1, selected ? 0xFFFFFFFF : PANEL_DARK);
			int color = shadeColor(i);
			g.fill(sx, sy, sx + SWATCH_SIZE, sy + SWATCH_SIZE, editor.advanced() ? color : dim(color));
		}
	}

	private static int dim(int argb) {
		int r = ((argb >> 16) & 0xFF) / 2 + 64;
		int gr = ((argb >> 8) & 0xFF) / 2 + 64;
		int b = (argb & 0xFF) / 2 + 64;
		return 0xFF000000 | (r << 16) | (gr << 8) | b;
	}

	private void drawPreview(GuiGraphicsExtractor g) {
		drawWell(g, PREVIEW_X, PREVIEW_Y, PREVIEW_W, PREVIEW_H);
		int[] b = bounds();
		for (Region r : editor.regions()) {
			int rx = leftPos + netPos(PREVIEW_X, PREVIEW_W, b[2], PREVIEW_SCALE, r.x(), b[0]);
			int ry = topPos + netPos(PREVIEW_Y, PREVIEW_H, b[3], PREVIEW_SCALE, r.y(), b[1]);
			drawArmor(g, r, rx, ry, PREVIEW_SCALE);
			int[] shaded = shaded(r.layer());
			for (int cy = 0; cy < r.h(); cy++) {
				for (int cx = 0; cx < r.w(); cx++) {
					int pixel = shaded[(r.y() + cy) * Cells.WIDTH + r.x() + cx];
					// Worn, a design draws every cell, over the armor's holes too.
					if ((pixel >>> 24) == 0) {
						continue;
					}
					int shade = DesignShader.shadeOf(pixel & 0xFF);
					int px = rx + cx * PREVIEW_SCALE;
					int py = ry + cy * PREVIEW_SCALE;
					g.fill(px, py, px + PREVIEW_SCALE, py + PREVIEW_SCALE, shadeColor(Math.max(shade, 0)));
				}
			}
		}
	}

	private void drawSlots(GuiGraphicsExtractor g) {
		for (Slot slot : menu.slots) {
			g.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, PANEL_DARK);
			g.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 17, topPos + slot.y + 17, PANEL_LIGHT);
			g.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF8B8B8B);
		}
		g.text(font, ">", leftPos + 246, topPos + TrimmingStationMenu.INPUT_Y + 4, TEXT_DARK, false);
	}
}
