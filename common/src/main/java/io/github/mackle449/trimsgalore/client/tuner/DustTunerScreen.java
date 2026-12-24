package io.github.mackle449.trimsgalore.client.tuner;

import io.github.mackle449.trimsgalore.platform.ClientServices;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.ArmorSets;
import io.github.mackle449.trimsgalore.client.DesignPage;
import io.github.mackle449.trimsgalore.client.IconPicker;
import io.github.mackle449.trimsgalore.client.GuiMemory;
import io.github.mackle449.trimsgalore.client.UiSounds;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.client.JournalDusts;
import io.github.mackle449.trimsgalore.client.PickerGrid;
import io.github.mackle449.trimsgalore.journal.Journal;
import io.github.mackle449.trimsgalore.journal.JournalEntry;
import io.github.mackle449.trimsgalore.client.station.VanillaDesigns;
import io.github.mackle449.trimsgalore.client.PreviewStand;
import io.github.mackle449.trimsgalore.client.PreviewViewer;
import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver;
import io.github.mackle449.trimsgalore.client.render.RainbowPulse;
import io.github.mackle449.trimsgalore.client.render.ScaledGuiItems;
import io.github.mackle449.trimsgalore.client.render.SpecialPresets;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.client.render.StyleSettings;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevels;
import io.github.mackle449.trimsgalore.pricing.DustBill;
import io.github.mackle449.trimsgalore.pricing.DustDesign;
import io.github.mackle449.trimsgalore.pricing.DustPricing;
import io.github.mackle449.trimsgalore.pricing.DustTuning;
import io.github.mackle449.trimsgalore.pricing.PigmentTable;
import io.github.mackle449.trimsgalore.trim.Oklab;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParamSpec;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.StyleParams.Value;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import io.github.mackle449.trimsgalore.tuner.DustTuner;
import io.github.mackle449.trimsgalore.tuner.DustTunerMenu;
import io.github.mackle449.trimsgalore.tuner.TunerBill;
import io.github.mackle449.trimsgalore.tuner.TunerPayloads;
import io.github.mackle449.trimsgalore.tuner.TunerSettings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimPattern;

/**
 * The Dust Tuner screen: the approved workbench mock (Tuner tab v189; bill and pricing layout v178), at its pixel
 * positions in a 320 x 240 panel. Main page: palette swatches (double-click pins), the color picker (saturation/value
 * square, hue bar, hex, Load...), Sat / Bri / Con / Hue, Blend / Flip / Undo / Redo on the left; armor and dust
 * previews, armor and count arrows, Style, Glow and Advanced... on the right; the dust slot right of the dust preview;
 * Needs (or Modify needs): one ingredient slot per bill row (v221: ghost icon + count when empty, red when short,
 * leftovers of a changed design red after the rows) -> Craft (and Modify) -> output. Load... = the shared
 * {@link IconPicker} (tabs Materials / Journal: a saved dust loads as far as it carries, {@link DustLoadPlan}). Advanced page: the style's controls ({@link TunerControls},
 * Pulsing's color-stop timeline on top) with the pattern, armor and 3D buttons beside it; opening it turns advanced on
 * for that style. With style None it has no controls (Reset off) and nothing turns advanced. "3D: On" (Main and Advanced)
 * opens the shared {@link PreviewViewer} panel beside the GUI.
 *
 * <p>Prices are the server's function on the synced pigments and tuning ({@link DustPricing}); the server prices
 * every craft again and ignores the screen. The bill's item list goes to the server as the slot layout
 * ({@link TunerPayloads.Layout}) whenever it changes.
 */
public class DustTunerScreen extends AbstractContainerScreen<DustTunerMenu> {
	private static final int WIDTH = 314;
	private static final int HEIGHT = 240;

	private static final int TEXT = 0xFF404040;
	private static final int TEXT_GRAY = 0xFF606060;
	private static final Identifier SLOT_SPRITE = Identifier.withDefaultNamespace("container/slot");
	private static final Identifier BUTTON = Identifier.withDefaultNamespace("widget/button");
	private static final Identifier BUTTON_HOVER = Identifier.withDefaultNamespace("widget/button_highlighted");
	private static final Identifier BUTTON_OFF = Identifier.withDefaultNamespace("widget/button_disabled");
	private static final Identifier SLIDER = Identifier.withDefaultNamespace("widget/slider");
	private static final Identifier SLIDER_HOVER = Identifier.withDefaultNamespace("widget/slider_highlighted");
	private static final Identifier HANDLE = Identifier.withDefaultNamespace("widget/slider_handle");
	private static final Identifier HANDLE_HOVER = Identifier.withDefaultNamespace("widget/slider_handle_highlighted");
	private static final Identifier CHECKBOX = Identifier.withDefaultNamespace("widget/checkbox");
	private static final Identifier CHECKBOX_HOVER = Identifier.withDefaultNamespace("widget/checkbox_highlighted");
	private static final Identifier CHECKBOX_ON = Identifier.withDefaultNamespace("widget/checkbox_selected");
	private static final Identifier CHECKBOX_ON_HOVER = Identifier.withDefaultNamespace("widget/checkbox_selected_highlighted");

	// design page (workbench v189 positions)
	private static final int SW_X = 8;
	private static final int SW_Y = 20;
	private static final int SW_STEP = 18;
	private static final int SV_X = 8;
	private static final int SV_Y = 40;
	private static final int SV_SIZE = 84;
	private static final int HUE_X = 96;
	private static final int BILL_X = DustTunerMenu.BILL_X;
	private static final int BILL_Y = DustTunerMenu.BILL_Y;
	private static final int BILL_PER_ROW = DustTunerMenu.BILL_PER_ROW;
	/** An empty bill slot's icon is faded toward the slot gray (workbench: opacity .35). */
	private static final int GHOST_FADE = 0xA68B8B8B;
	private static final int GHOST_COUNT = 0xFFC0C0C0;
	private static final int SHORT_TINT = 0x73C81E1E;
	private static final int SHORT_COUNT = 0xFFFF5555;
	// Load... picker: placed next to the Load button by PopupPlacement (6 columns, tabs Materials / Journal)
	private static final int LOAD_COLS = 6;
	private static final int LOAD_TABS_H = 14;
	private static final int GLOW_X = 164;
	private static final int GLOW_Y = 116;

	// advanced page
	private static final int ADV_X = 8;
	private static final int ADV_Y = 22;
	private static final int ADV_W = 292;
	private static final int ADV_H = 188;
	/** The picker popup's size: the 3D well's width, four rows of slots and a footer button (placed by the viewer, {@code ViewerLayout.pickerBox}). */
	private static final int PICKER_W = 148;
	private static final int PICKER_H = 103;
	/** The count row sits right under the dust window (the old armor arrows' row is gone). */
	private static final int COUNT_Y = 58;
	// the Pulsing timeline (workbench TL)
	private static final int TL_W = ADV_W;
	private static final int TL_H = 76;
	private static final int TL_X0 = 2;
	private static final int TL_BAND = 2;
	private static final int TL_STRIP = 14;
	private static final int TL_TOP = 28;
	private static final int TL_BOT = 73;

	/** Workbench order of the style cycle (STYLES); others after by id. */
	private static final List<String> STYLE_ORDER = List.of("pulsing", "twinkling", "magmatic", "gateway", "voided", "echoing", "slime");
	private static final List<String> MATERIALS =
		List.of("quartz", "iron", "netherite", "redstone", "copper", "gold", "emerald", "diamond", "lapis", "amethyst", "resin", "coal");
	/** The Load picker's icon per material (vanilla items). */
	private static final Item[] MATERIAL_ICONS = {Items.QUARTZ, Items.IRON_INGOT, Items.NETHERITE_INGOT, Items.REDSTONE, Items.COPPER_INGOT,
		Items.GOLD_INGOT, Items.EMERALD, Items.DIAMOND, Items.LAPIS_LAZULI, Items.AMETHYST_SHARD, Items.RESIN_BRICK, Items.COAL};

	private enum Page {
		MAIN, ADVANCED
	}

	private final TunerPalette palette;
	private double[] hsv;
	private final List<Optional<Holder<TrimStyle>>> styles = new ArrayList<>();
	private int styleIndex;
	private boolean glow;
	private int count = 1;
	private int armorIndex;
	private final List<Holder<TrimPattern>> patterns = new ArrayList<>();
	private int patternIndex;
	/** A saved journal design picked on the pattern picker's journal page; it replaces the vanilla pattern in the previews. */
	private Optional<TrimDesign> customDesign = Optional.empty();
	/** The pattern picker's page (remembered per session). */
	private DesignPage patternPage = GuiMemory.designPage(false);
	/** The two preview windows (GUI-relative {x0, y0, x1, y1}): no popup covers them. */
	private static final int[][] WINDOWS = {{164, 20, 230, 86}, {234, 20, 268, 54}};
	/** Per style id: the Advanced page's values; a style is "advanced on" once its page was opened (or a loaded stack had params). */
	private final Map<Identifier, TreeMap<String, Value>> advanced = new HashMap<>();
	private final Set<Identifier> advancedOn = new HashSet<>();
	private Page page = Page.MAIN;
	private boolean modifyHover;
	/** The shared icon picker (patterns or armor sets); opened by the two corner buttons of the armor preview. */
	private final IconPicker picker = new IconPicker();
	private enum PickerKind {
		PATTERN, ARMOR, LOAD
	}
	private PickerKind pickerKind;

	private ItemStack seenDust = ItemStack.EMPTY;
	/** The GUI memory is applied once per screen (a resize re-runs init and keeps the live state). */
	private boolean memoryRestored;

	// widgets
	private EditBox hexBox;
	private Button loadButton;
	private final Button[] adjustButtons = new Button[8];
	private Button blendButton;
	private Button flipButton;
	private Button undoButton;
	private Button redoButton;
	private Button minusButton;
	private Button plusButton;
	private Button styleButton;
	private Button advancedButton;
	private Button craftButton;
	private Button modifyButton;
	private Button resetButton;
	private Button doneButton;
	/** The bill's item list last laid out (sent to the server). */
	private List<Item> sentLayout;

	// pointer state
	private int dragTarget = -1; // 0 sv, 1 hue, 2 timeline, 3 slider row
	private double[] dragRef;
	private boolean dragIsPoint;
	private int dragRow = -1;
	private int lastSwatch = -1;
	private long lastSwatchTime;
	private double advScroll;
	private int selectedStop = -1;
	/** Timeline snapping (the Snap button); UI-only, never saved in the dust. */
	private boolean snapOn = true;

	// caches
	private DynamicTexture svTexture;
	private Identifier svId;
	private double svHue = Double.NaN;
	private String billKey = "";
	private DustBill bill;
	private List<TunerBill.Row> craftRows = List.of();
	/** The shared 3D panel (open + walk remembered per session in {@link GuiMemory.Tuner}). */
	private final PreviewViewer viewer = new PreviewViewer();

	public DustTunerScreen(DustTunerMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
		palette = new TunerPalette(materialPalette("gold").orElse(new int[] {
			0xFFDEB12D, 0xFFD5A42A, 0xFFB98F22, 0xFFA77E1B, 0xFF936F17, 0xFF846311, 0xFF6F520E, 0xFF5C430A}));
		titleLabelX = 8;
		titleLabelY = 6;
		inventoryLabelX = DustTunerMenu.INVENTORY_X;
		inventoryLabelY = DustTunerMenu.INVENTORY_Y - 10;
	}

	private static Optional<int[]> materialPalette(String material) {
		Identifier id = "coal".equals(material) ? TrimsGalore.id("trim/coal") : Identifier.withDefaultNamespace("trim/" + material);
		return BlendPaletteResolver.palette(id).map(p -> p.colors().stream().mapToInt(Integer::intValue).toArray());
	}

	// ---- setup ------------------------------------------------------------------------------------------

	@Override
	protected void init() {
		super.init();
		if (styles.isEmpty()) {
			loadRegistries();
		}
		if (!memoryRestored) {
			memoryRestored = true;
			io.github.mackle449.trimsgalore.client.GuiMemory.tuner().ifPresent(this::restoreMemory);
		}
		leftPos = viewer.init(width, leftPos, imageWidth, topPos, imageHeight, this::addWidget);
		hexBox = addRenderableWidget(new EditBox(font, leftPos + 108, topPos + 40, 48, 14, Component.translatable("screen.trimsgalore.tuner.hex")));
		hexBox.setMaxLength(7);
		hexBox.setResponder(this::hexTyped);
		loadButton = button("load", leftPos + 108, topPos + 58, 48, 14, this::pickLoad);
		String[] kinds = {"sat", "bri", "con", "hue"};
		for (int n = 0; n < 4; n++) {
			String kind = kinds[n];
			Tooltip adjustTip = Tooltip.create(Component.translatable("screen.trimsgalore.tuner.adjust.tooltip." + kind));
			adjustButtons[n * 2] = addRenderableWidget(Button.builder(Component.literal("-"), b -> palette.adjust(kind, -(hasShiftDown() ? 4 : 1)))
				.bounds(leftPos + 132, topPos + 75 + n * 12, 11, 11).tooltip(adjustTip).build());
			adjustButtons[n * 2 + 1] = addRenderableWidget(Button.builder(Component.literal("+"), b -> palette.adjust(kind, hasShiftDown() ? 4 : 1))
				.bounds(leftPos + 145, topPos + 75 + n * 12, 11, 11).tooltip(adjustTip).build());
		}
		blendButton = button("blend", leftPos + 8, topPos + 128, 48, 14, palette::blend);
		flipButton = button("flip", leftPos + 60, topPos + 128, 30, 14, palette::flip);
		undoButton = button("undo", leftPos + 93, topPos + 128, 30, 14, () -> palette.undo(-1));
		redoButton = button("redo", leftPos + 126, topPos + 128, 30, 14, () -> palette.undo(1));
		tip(loadButton, "load");
		tip(blendButton, "blend");
		tip(flipButton, "flip");
		tip(undoButton, "undo");
		tip(redoButton, "redo");
		minusButton = addRenderableWidget(Button.builder(Component.literal("-"), b -> count = Math.max(1, count - 1))
			.bounds(leftPos + 234, topPos + COUNT_Y, 12, 12).build());
		plusButton = addRenderableWidget(Button.builder(Component.literal("+"), b -> count = Math.min(maxCount(), count + 1))
			.bounds(leftPos + 294, topPos + COUNT_Y, 12, 12).build());
		styleButton = addRenderableWidget(Button.builder(Component.empty(), b -> cycleStyle(1)).bounds(leftPos + 164, topPos + 92, 142, 20).build());
		advancedButton = button("advanced", leftPos + 226, topPos + 118, 80, 14, this::openAdvanced);
		tip(advancedButton, "advanced");
		craftButton = button("craft", leftPos + 180, topPos + 214, 60, 14, this::craft);
		modifyButton = button("modify", leftPos + 218, topPos + 214, 38, 14, this::modify);
		resetButton = button("reset", leftPos + 122, topPos + 4, 50, 14, this::resetAdvanced);
		doneButton = button("done", leftPos + 176, topPos + 4, 50, 14, () -> setPage(Page.MAIN));
		// The picker buttons live in the 3D well's bottom corners: armor left, pattern right (hidden with the panel).
		viewer.corners(
			new PreviewViewer.Corner(() -> armorIcon(armorIndex),
				() -> Component.translatable("screen.trimsgalore.tuner.armor_button", armorName(armorIndex)), this::pickArmor),
			new PreviewViewer.Corner(() -> customDesign.isPresent() ? new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get())
					: patterns.isEmpty() ? ItemStack.EMPTY : patternIcon(patternIndex),
				() -> Component.translatable("screen.trimsgalore.tuner.trim", patternName()),
				this::pickPattern));
		addRenderableWidget(viewer.toggleButton(this::rebuildWidgets));
		syncWidgets();
	}

	/** Gives {@code b} the tooltip {@code screen.trimsgalore.tuner.<key>.tooltip}. */
	private static void tip(Button b, String key) {
		b.setTooltip(Tooltip.create(Component.translatable("screen.trimsgalore.tuner." + key + ".tooltip")));
	}

	/** The player's synced knowledge level. */
	private int known() {
		return minecraft == null || minecraft.player == null ? Integer.MAX_VALUE : Knowledge.effectiveLevel(minecraft.player);
	}

	/** Knowledge {@code style} needs (0 if the player already has it). */
	private int styleNeeds(Optional<Holder<TrimStyle>> style) {
		int need = style.isPresent() ? KnowledgeLevels.synced().styleLevel() : 0;
		return need > known() ? need : 0;
	}

	private int glowNeeds() {
		int need = KnowledgeLevels.synced().glowLevel();
		return need > known() ? need : 0;
	}

	private Button button(String key, int x, int y, int w, int h, Runnable action) {
		return addRenderableWidget(Button.builder(Component.translatable("screen.trimsgalore.tuner." + key), b -> action.run()).bounds(x, y, w, h).build());
	}

	private static boolean hasShiftDown() {
		return net.minecraft.client.Minecraft.getInstance().hasShiftDown();
	}

	private void loadRegistries() {
		styles.add(Optional.empty());
		HolderLookup.RegistryLookup<TrimStyle> lookup = minecraft.level.registryAccess().lookupOrThrow(TrimStyle.KEY);
		List<Holder.Reference<TrimStyle>> all = new ArrayList<>(lookup.listElements().toList());
		all.sort(Comparator.<Holder.Reference<TrimStyle>>comparingInt(h -> {
			int i = STYLE_ORDER.indexOf(h.key().identifier().getPath());
			return TrimsGalore.MOD_ID.equals(h.key().identifier().getNamespace()) && i >= 0 ? i : STYLE_ORDER.size();
		}).thenComparing(h -> h.key().identifier().toString()));
		all.forEach(h -> styles.add(Optional.of(h)));
		styleIndex = 0; // a fresh tuner starts on None (user, 2026-11-24); GuiMemory or a dust in the slot overrides it
		minecraft.level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).listElements()
			.sorted(Comparator.comparing(h -> h.key().identifier().toString()))
			.forEach(patterns::add);
		for (int i = 0; i < patterns.size(); i++) {
			if (patterns.get(i).is(Identifier.withDefaultNamespace("sentry"))) {
				patternIndex = i;
			}
		}
	}

	private int maxCount() {
		return DustTuning.synced().maxCount();
	}

	// ---- state ------------------------------------------------------------------------------------------

	private Optional<Holder<TrimStyle>> style() {
		return styles.isEmpty() ? Optional.empty() : styles.get(styleIndex);
	}

	private Optional<Identifier> styleId() {
		return style().flatMap(Holder::unwrapKey).map(ResourceKey::identifier);
	}

	private Map<String, StyleParamSpec> specs() {
		return style().map(s -> s.value().params()).orElse(Map.of());
	}

	/** The current style's advanced values, defaults filled in for every declared param. */
	private TreeMap<String, Value> values() {
		Identifier id = styleId().orElse(TrimsGalore.id("none"));
		TreeMap<String, Value> v = advanced.computeIfAbsent(id, k -> new TreeMap<>());
		specs().forEach((name, spec) -> v.putIfAbsent(name, TunerControls.defaultValue(spec)));
		return v;
	}

	private boolean advancedActive() {
		return styleId().map(advancedOn::contains).orElse(false);
	}

	/** Style, glow and (advanced on) the style's params: what Craft and Modify send. */
	public TunerSettings settings() {
		Optional<StyleParams> params = advancedActive() ? Optional.of(new StyleParams(values())) : Optional.empty();
		return new TunerSettings(style(), glow, params).sanitized();
	}

	private void setPage(Page p) {
		page = p;
		menu.setAdvancedPage(p == Page.ADVANCED);
		advScroll = 0;
		selectedStop = -1;
		picker.close();
	}

	// ---- preview pickers --------------------------------------------------------------------------------

	private void openPicker(PickerKind kind, boolean rightCorner, List<IconPicker.Entry> entries, IconPicker.Footer footer) {
		pickerKind = kind;
		List<IconPicker.Tab> tabs = List.of(new IconPicker.Tab(Component.empty(), entries));
		picker.open(viewer.cornerBox(rightCorner), PICKER_W, PICKER_H, 0, tabs, footer, windowBoxes());
	}

	/** The two preview windows in screen coordinates {x, y, w, h}: no popup should cover them. */
	private List<int[]> windowBoxes() {
		List<int[]> boxes = new ArrayList<>();
		for (int[] w : WINDOWS) {
			boxes.add(new int[] {leftPos + w[0], topPos + w[1], w[2] - w[0], w[3] - w[1]});
		}
		return boxes;
	}

	/** The armor button: every full set, shown by its chestplate. */
	private void pickArmor() {
		if (picker.isOpen() && pickerKind == PickerKind.ARMOR) {
			picker.close();
			return;
		}
		List<IconPicker.Entry> entries = new ArrayList<>();
		for (int i = 0; i < ArmorSets.FULL.size(); i++) {
			int index = i;
			entries.add(new IconPicker.Entry(armorIcon(i), armorName(i), () -> armorIndex = index));
		}
		openPicker(PickerKind.ARMOR, false, entries, null);
	}

	/** The pattern button: the vanilla patterns (shown by their templates), or the saved journal designs; a footer button switches page. */
	private void pickPattern() {
		if (picker.isOpen() && pickerKind == PickerKind.PATTERN) {
			picker.close();
			return;
		}
		openPatternPage();
	}

	private void openPatternPage() {
		List<IconPicker.Entry> entries = new ArrayList<>();
		if (patternPage == DesignPage.JOURNAL) {
			for (TrimDesign design : Journal.data(minecraft.player).designs()) {
				Component name = Component.literal(design.name().orElse(""));
				entries.add(new IconPicker.Entry(new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()), name, () -> customDesign = Optional.of(design)));
			}
		} else {
			for (int i = 0; i < patterns.size(); i++) {
				int index = i;
				entries.add(new IconPicker.Entry(patternIcon(i), patterns.get(i).value().description(), () -> {
					patternIndex = index;
					customDesign = Optional.empty();
				}));
			}
		}
		openPicker(PickerKind.PATTERN, true, entries, new IconPicker.Footer(patternPage.switchLabel(), () -> {
			patternPage = patternPage.other();
			GuiMemory.rememberDesignPage(false, patternPage);
			openPatternPage();
		}));
	}

	/** The chosen pattern's name: the saved design's, or the vanilla pattern's. */
	private Component patternName() {
		if (customDesign.isPresent()) {
			return Component.literal(customDesign.get().name().orElse(""));
		}
		return patterns.isEmpty() ? Component.empty() : patterns.get(patternIndex).value().description();
	}

	private static ItemStack armorIcon(int index) {
		return new ItemStack(ArmorSets.items(ArmorSets.FULL.get(index))[1]);
	}

	private static Component armorName(int index) {
		return Component.translatable("screen.trimsgalore.tuner.armor." + ArmorSets.FULL.get(index));
	}

	/** The pattern's template item by vanilla's naming (paper if a pack's pattern has none). */
	private ItemStack patternIcon(int index) {
		return patterns.get(index).unwrapKey()
			.flatMap(k -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(VanillaDesigns.templateItemId(k.identifier())))
			.map(ItemStack::new).orElse(new ItemStack(Items.PAPER));
	}

	/** The Load... button: tabs Materials (vanilla palettes) and Journal (saved dusts), under the button, kept on screen. */
	private void pickLoad() {
		if (picker.isOpen() && pickerKind == PickerKind.LOAD) {
			picker.close();
			return;
		}
		List<IconPicker.Entry> materials = new ArrayList<>();
		for (int i = 0; i < MATERIALS.size(); i++) {
			String material = MATERIALS.get(i);
			materials.add(new IconPicker.Entry(new ItemStack(MATERIAL_ICONS[i]), materialName(material), () -> load(material)));
		}
		List<IconPicker.Entry> journal = new ArrayList<>();
		for (JournalEntry entry : Journal.data(minecraft.player).entries()) {
			ItemStack icon = JournalDusts.stack(entry, this::styleHolder);
			journal.add(new IconPicker.Entry(icon, Component.literal(entry.name()), () -> loadJournal(entry)));
		}
		pickerKind = PickerKind.LOAD;
		List<IconPicker.Tab> tabs = List.of(new IconPicker.Tab(Component.translatable("screen.trimsgalore.station.tab.materials"), materials),
			new IconPicker.Tab(Component.translatable("screen.trimsgalore.station.tab.journal"), journal));
		picker.open(new int[] {loadButton.getX(), loadButton.getY(), loadButton.getWidth(), loadButton.getHeight()},
			PickerGrid.widthFor(LOAD_COLS), LOAD_TABS_H + PickerGrid.heightFor(3), 0, tabs, windowBoxes());
	}

	private Optional<Holder<TrimStyle>> styleHolder(Identifier id) {
		return minecraft.level.registryAccess().lookupOrThrow(TrimStyle.KEY).get(ResourceKey.create(TrimStyle.KEY, id)).map(h -> (Holder<TrimStyle>) h);
	}

	/** Loads a saved journal dust for editing, as far as it carries it ({@link DustLoadPlan}). */
	private void loadJournal(JournalEntry entry) {
		DustLoadPlan plan = DustLoadPlan.of(entry);
		plan.palette().ifPresent(source -> {
			Optional<TrimPalette> colors = switch (source) {
				case PaletteSource.Colors c -> Optional.of(c.palette());
				case PaletteSource.Blend b -> BlendPaletteResolver.resolve(b.composition(), Optional.empty());
				default -> Optional.empty();
			};
			colors.ifPresent(p -> palette.load(p.colors().stream().mapToInt(Integer::intValue).toArray()));
			hsv = null;
		});
		loadSettings(new TunerSettings(plan.style().flatMap(this::styleHolder), plan.glow(), plan.params()).sanitized());
	}

	private void openAdvanced() {
		styleId().ifPresent(id -> {
			advancedOn.add(id); // opening the page turns advanced on for the style (user, 2026-11-15)
			values();
		});
		setPage(Page.ADVANCED); // style None: no controls (user, 2026-11-28)
	}

	private void resetAdvanced() {
		styleId().ifPresent(id -> advanced.remove(id));
		values();
		selectedStop = -1;
	}

	private void cycleStyle(int dir) {
		styleIndex = Math.floorMod(styleIndex + dir, styles.size());
		hsv = null;
	}

	/**
	 * Loads {@code settings} (workbench {@code tuSettingsFrom}): the style and glow; every style's advanced values back
	 * to defaults and off, then the loaded params (if any) on for that style.
	 */
	private void loadSettings(TunerSettings settings) {
		int i = styles.indexOf(settings.style().map(s -> (Holder<TrimStyle>) s));
		if (i < 0 && settings.style().isPresent()) {
			for (int k = 0; k < styles.size(); k++) {
				if (styles.get(k).isPresent() && styles.get(k).get().unwrapKey().equals(settings.style().get().unwrapKey())) {
					i = k;
				}
			}
		}
		styleIndex = Math.max(0, i);
		glow = settings.glow();
		advanced.clear();
		advancedOn.clear();
		settings.params().ifPresent(p -> styleId().ifPresent(id -> {
			advanced.put(id, new TreeMap<>(p.values()));
			advancedOn.add(id);
		}));
	}

	/** A dust that appeared in the dust slot: its palette (special: the preset's) and settings. */
	private void loadDust(ItemStack dust) {
		TrimStyleComponent component = dust.get(TrimsGaloreComponents.STYLE.get());
		Optional<Holder<TrimStyle>> style = component == null ? Optional.empty() : component.style();
		boolean special = io.github.mackle449.trimsgalore.trim.TunedDust.isSpecial(dust);
		Optional<TrimPalette> colors = dust.has(TrimsGaloreComponents.TUNED.get()) && !special ? dust.get(TrimsGaloreComponents.TUNED.get()).palette()
			: dust.has(TrimsGaloreComponents.DUST.get()) ? BlendPaletteResolver.resolve(dust.get(TrimsGaloreComponents.DUST.get()), Optional.empty())
			: SpecialPresets.palette(new PaletteSource.None(), style);
		colors.ifPresent(p -> palette.set(p.colors().stream().mapToInt(Integer::intValue).toArray()));
		hsv = null;
		TunerSettings settings = TunerSettings.of(dust).orElse(TunerSettings.NONE);
		if (special) {
			StyleParams shown = TunerPresets.special(style.get().value().effect(), style.get().value().params(), settings.params());
			settings = new TunerSettings(style, settings.glow(), Optional.of(shown)).sanitized();
		}
		loadSettings(settings);
	}

	@Override
	protected void containerTick() {
		syncLayout();
		ItemStack dust = menu.getSlotItem(DustTunerMenu.DUST_SLOT);
		if (!ItemStack.matches(dust, seenDust)) {
			boolean sameDust = ItemStack.isSameItemSameComponents(dust, seenDust);
			seenDust = dust.copy();
			if (!dust.isEmpty() && !sameDust) {
				loadDust(dust);
			}
		}
	}

	// ---- pricing ----------------------------------------------------------------------------------------

	private DustDesign design() {
		return new DustDesign(java.util.Arrays.stream(palette.colors()).boxed().toList(), style(), glow);
	}

	/** The server's bill for the design (recomputed when the design changes); null without synced pigments. */
	private DustBill bill() {
		PigmentTable table = PigmentTable.synced();
		String key = java.util.Arrays.toString(palette.colors()) + styleIndex + glow + count + System.identityHashCode(table)
			+ DustTuning.synced();
		if (!key.equals(billKey)) {
			billKey = key;
			bill = table.isEmpty() ? null : DustPricing.price(design(), Math.min(count, maxCount()), table, DustTuning.synced());
			craftRows = bill == null ? List.of() : TunerBill.craft(bill, DustTuning.synced(), style());
		}
		return bill;
	}

	private String modifyKey = "";
	private List<TunerBill.Row> modifyRows = List.of();

	/** The Modify bill for the dust in the slot (recomputed when the design or the dust changes). */
	private List<TunerBill.Row> modifyRows() {
		ItemStack dust = menu.getSlotItem(DustTunerMenu.DUST_SLOT);
		PigmentTable table = PigmentTable.synced();
		if (dust.isEmpty() || table.isEmpty()) {
			return List.of();
		}
		TunerSettings settings = settings();
		String key = java.util.Arrays.toString(palette.colors()) + settings + dust + dust.getComponents() + System.identityHashCode(table) + DustTuning.synced();
		if (!key.equals(modifyKey)) {
			modifyKey = key;
			DustBill one = DustPricing.price(design(), 1, table, DustTuning.synced());
			modifyRows = TunerBill.modify(dust, one, settings, table, DustTuning.synced());
		}
		return modifyRows;
	}

	/** Lays the ingredient slots out by the craft bill's items (Modify's rows are always among them) when they change. */
	private void syncLayout() {
		bill();
		List<Item> items = craftRows.stream().map(r -> r.icon().getItem()).toList();
		if (!items.equals(sentLayout)) {
			sentLayout = items;
			if (menu.setLayout(items, minecraft.level.registryAccess())) {
				ClientServices.NETWORK.sendToServer(new TunerPayloads.Layout(menu.containerId, items));
			}
		}
	}

	/**
	 * What the ingredient slot {@code row} shows: its row's icon (none after the rows), how many it needs now, if it is
	 * drawn red (its row short, or a stack that counts toward no row: {@code notOnBill}).
	 */
	private record BillSlot(ItemStack icon, int need, boolean isShort, boolean notOnBill) {
	}

	private BillSlot billSlot(int row, ItemStack held) {
		List<Item> layout = menu.layoutItems();
		ItemStack icon = row < layout.size() ? new ItemStack(layout.get(row)) : ItemStack.EMPTY;
		TunerBill.Row own = null;
		for (TunerBill.Row r : shownRows()) {
			if (!icon.isEmpty() && r.matches().test(icon)) {
				own = r;
			}
		}
		int need = own == null ? 0 : own.count(); // 0: not on the bill shown now (Modify needs less)
		if (held.isEmpty() || own != null && own.matches().test(held)) {
			return new BillSlot(icon, need, own != null && !held.isEmpty() && TunerBill.have(menu.ingredients(), own) < need, false);
		}
		// A second kind for a row (charcoal beside coal) or a leftover of a changed design: neutral while it counts
		// toward some row, red otherwise.
		boolean counts = false;
		for (TunerBill.Row r : craftRows) {
			counts |= r.matches().test(held);
		}
		for (TunerBill.Row r : shownRows()) {
			counts |= r.matches().test(held);
		}
		if (own == null && !counts && !icon.isEmpty()) {
			counts = icon.getItem() == held.getItem(); // its own slot, off the bill shown now (Modify)
		}
		return new BillSlot(icon, need, !counts, !counts);
	}

	/** A stack in the bill slots that counts toward no row says so in its tooltip. */
	@Override
	protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
		List<Component> lines = super.getTooltipFromContainerItem(stack);
		if (hoveredSlot != null && hoveredSlot.container == menu.ingredients()
			&& billSlot(hoveredSlot.getContainerSlot(), hoveredSlot.getItem()).notOnBill()) {
			lines = new ArrayList<>(lines);
			lines.add(Component.translatable("screen.trimsgalore.tuner.not_on_bill").withStyle(net.minecraft.ChatFormatting.RED));
		}
		return lines;
	}

	/** Why Craft (or, hovered, Modify) is off; "Creative: free" for infinite materials; empty when it is on. */
	private Optional<Component> status() {
		if (creative()) {
			return Optional.of(Component.translatable("screen.trimsgalore.tuner.creative"));
		}
		boolean mod = modifyHover && showModify();
		if (craftButton == null || (mod ? modifyButton : craftButton).active) {
			return Optional.empty();
		}
		int lockedAt = Math.max(styleNeeds(style()), glowNeeds());
		if (lockedAt > 0) {
			return Optional.of(Component.translatable("trimsgalore.knowledge.needed", lockedAt));
		}
		if (bill == null) {
			return Optional.of(Component.translatable("screen.trimsgalore.tuner.result.no_pigments"));
		}
		if (mod && !DustTuner.modifyAllowed(menu.getSlotItem(DustTunerMenu.DUST_SLOT), settings())) {
			return Optional.of(Component.translatable("screen.trimsgalore.tuner.result.style_locked"));
		}
		if (!mod && !outputFits()) {
			return Optional.of(Component.translatable("screen.trimsgalore.tuner.status.output_full"));
		}
		return Optional.of(Component.translatable("screen.trimsgalore.tuner.status.fill"));
	}

	/** The colors the dust gets: the design's own. */
	private TrimPalette shownPalette() {
		return TrimPalette.of(palette.colors());
	}

	private boolean showModify() {
		return !menu.getSlotItem(DustTunerMenu.DUST_SLOT).isEmpty();
	}

	private List<TunerBill.Row> shownRows() {
		bill();
		return modifyHover && showModify() ? modifyRows() : craftRows;
	}

	// ---- actions ----------------------------------------------------------------------------------------

	private void craft() {
		ClientServices.NETWORK.sendToServer(new TunerPayloads.Craft(menu.containerId, java.util.Arrays.stream(palette.colors()).boxed().toList(),
			settings(), count));
	}

	private void modify() {
		ClientServices.NETWORK.sendToServer(new TunerPayloads.Modify(menu.containerId, java.util.Arrays.stream(palette.colors()).boxed().toList(), settings()));
	}

	private void load(String material) {
		int[] next = materialPalette(material).orElse(null);
		if (next != null) {
			palette.load(next);
			hsv = null;
		}
	}

	private void hexTyped(String text) {
		if (!hexBox.isFocused()) {
			return;
		}
		String s = text.trim().startsWith("#") ? text.trim() : "#" + text.trim();
		if (s.matches("#[0-9a-fA-F]{6}")) {
			int c = 0xFF000000 | Integer.parseInt(s.substring(1), 16);
			if (c != palette.color(palette.selected())) {
				palette.setColor(c, Util.getMillis());
				hsv = null;
			}
		}
	}

	// ---- widgets ----------------------------------------------------------------------------------------

	private void syncWidgets() {
		boolean main = page == Page.MAIN;
		boolean design = main;
		for (Button b : List.of(loadButton, blendButton, flipButton, undoButton, redoButton, minusButton, plusButton)) {
			b.visible = design;
		}
		if (!viewer.open() && pickerKind != PickerKind.LOAD) {
			picker.close(); // the pattern and armor buttons live in the 3D panel
		}
		for (Button b : adjustButtons) {
			b.visible = design;
		}
		hexBox.visible = design;
		blendButton.active = palette.canBlend();
		undoButton.active = palette.canUndo();
		redoButton.active = palette.canRedo();
		minusButton.active = count > 1;
		plusButton.active = count < maxCount();
		styleButton.visible = main;
		int styleNeed = styleNeeds(style());
		styleButton.setMessage(Component.translatable("screen.trimsgalore.tuner.style", styleName(style()))
			.withStyle(styleNeed > 0 ? net.minecraft.ChatFormatting.DARK_GRAY : net.minecraft.ChatFormatting.WHITE));
		styleButton.setTooltip(styleNeed > 0 ? Tooltip.create(Component.translatable("trimsgalore.knowledge.needed", styleNeed)) : null);
		advancedButton.visible = main;
		tip(advancedButton, style().isPresent() ? "advanced" : "advanced.none");
		boolean modifyShown = design && showModify();
		craftButton.visible = main;
		craftButton.setWidth(modifyShown ? 36 : 60);
		modifyButton.visible = modifyShown;
		if (design) {
			bill();
			boolean free = creative();
			boolean locked = styleNeed > 0 || glowNeeds() > 0;
			craftButton.active = !locked && bill != null && (free || TunerBill.covered(menu.ingredients(), craftRows)) && outputFits();
			modifyButton.active = modifyShown && !locked && bill != null && (free || TunerBill.covered(menu.ingredients(), modifyRows()))
				&& DustTuner.modifyAllowed(menu.getSlotItem(DustTunerMenu.DUST_SLOT), settings());
		}
		boolean adv = page == Page.ADVANCED;
		resetButton.visible = adv;
		resetButton.active = style().isPresent(); // None has nothing to reset
		doneButton.visible = adv;
		viewer.sync();
		if (!hexBox.isFocused()) {
			String hex = String.format("#%06x", palette.color(palette.selected()) & 0xFFFFFF);
			if (!hex.equals(hexBox.getValue())) {
				hexBox.setValue(hex);
			}
		}
	}

	private boolean outputFits() {
		ItemStack out = menu.getSlotItem(DustTunerMenu.OUTPUT_SLOT);
		if (out.isEmpty()) {
			return true;
		}
		ItemStack result = DustTuner.tunedDust(shownPalette(), settings(), count);
		return ItemStack.isSameItemSameComponents(out, result) && out.getCount() + count <= out.getMaxStackSize();
	}

	private static Component styleName(Optional<Holder<TrimStyle>> style) {
		return style.<Component>map(s -> s.value().description()).orElse(Component.translatable("screen.trimsgalore.tuner.style.none"));
	}

	// ---- previews ---------------------------------------------------------------------------------------

	private Optional<Holder<TrimPattern>> pattern() {
		return patterns.isEmpty() ? Optional.empty() : Optional.of(patterns.get(patternIndex));
	}

	/** An armor piece wearing the design (the colors the dust gets) with the current settings. */
	private ItemStack previewPiece(Item item) {
		return pattern().map(p -> {
			TunerSettings s = settings();
			return PreviewStand.trimmed(item, new TrimsGaloreTrim(customDesign.<PatternSource>map(PatternSource.Design::new).orElseGet(() -> new PatternSource.Vanilla(p)), new PaletteSource.Colors(shownPalette()),
				s.style(), s.glow(), s.params()));
		}).orElseGet(() -> new ItemStack(item));
	}

	private ItemStack previewDust() {
		return DustTuner.tunedDust(shownPalette(), settings(), 1);
	}

	/** The 3D stand's pieces: the selected armor's four, wearing the design with the current settings. */
	private ItemStack[] standPieces() {
		Item[] set = ArmorSets.items(ArmorSets.FULL.get(armorIndex));
		ItemStack[] pieces = new ItemStack[PreviewStand.PIECES.length];
		for (int i = 0; i < pieces.length; i++) {
			pieces[i] = previewPiece(set[i]);
		}
		return pieces;
	}

	/**
	 * The shared 3D panel. The stand is redressed only when what it wears changes (the styles animate on their own
	 * clock, so a still look needs no new stacks).
	 */
	private void drawView(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		viewer.dress(List.of(armorIndex, patternIndex, customDesign, shownPalette(), settings()), this::standPieces);
		viewer.draw(g, mouseX, mouseY, partialTick, null, null);
	}

	// ---- drawing ----------------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		syncWidgets();
		g.fill(leftPos, topPos, leftPos + WIDTH, topPos + HEIGHT, 0xFFFFFFFF);
		g.fill(leftPos + 1, topPos + 1, leftPos + WIDTH, topPos + HEIGHT, 0xFF555555);
		g.fill(leftPos + 1, topPos + 1, leftPos + WIDTH - 1, topPos + HEIGHT - 1, 0xFFC6C6C6);
		if (page == Page.ADVANCED) {
			drawAdvanced(g, mouseX, mouseY);
			if (viewer.open() && !viewer.overlays()) {
				drawView(g, mouseX, mouseY, partialTick);
			}
			return;
		}
		for (Slot slot : menu.slots) {
			if (slot.isActive()) {
				g.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_SPRITE, leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18);
			}
		}
		drawDesign(g, mouseX, mouseY);
		drawGlow(g, mouseX, mouseY);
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

	/** The panel counts as inside the GUI, so a click there never drops the carried stack. */
	@Override
	protected boolean hasClickedOutside(double mx, double my, int xo, int yo) {
		return super.hasClickedOutside(mx, my, xo, yo) && !viewer.inPanel(mx, my);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (page == Page.ADVANCED) {
			g.text(font, styleName(style()), 8, 6, TEXT, false);
			return;
		}
		g.text(font, title, titleLabelX, titleLabelY, TEXT, false);
		g.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);
		boolean mod = modifyHover && showModify();
		g.text(font, Component.translatable("screen.trimsgalore.tuner." + (mod ? "modify_needs" : "needs")), 180, 150, TEXT, false);
		status().ifPresent(line -> g.text(font, line, 180, 198, TEXT_GRAY, false));
		if (!showModify()) {
			g.text(font, ">", 254, 217, TEXT, false);
		}
		String[] labels = {"sat", "bri", "con", "hue"};
		for (int n = 0; n < 4; n++) {
			g.text(font, Component.translatable("screen.trimsgalore.tuner." + labels[n]), 108, 77 + n * 12, TEXT, false);
		}
		center(g, Component.literal("x" + count), 270, COUNT_Y + 2, TEXT, false);
	}

	private static Component materialName(String material) {
		return Component.translatable(("coal".equals(material) ? TrimsGalore.id(material) : Identifier.withDefaultNamespace(material))
			.toLanguageKey("trim_material"));
	}

	/**
	 * Bill slots (workbench v221): an empty row slot shows its row's item faded with the count needed; a short row (or a
	 * leftover whose row went away) is tinted red with its count in red; otherwise a plain slot.
	 */
	@Override
	protected void extractSlot(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY) {
		if (slot.container != menu.ingredients() || isQuickCrafting && quickCraftSlots.contains(slot)) {
			super.extractSlot(g, slot, mouseX, mouseY);
			return;
		}
		ItemStack held = slot.getItem();
		BillSlot bs = billSlot(slot.getContainerSlot(), held);
		int x = slot.x;
		int y = slot.y;
		if (held.isEmpty()) {
			if (!bs.icon().isEmpty()) {
				g.item(bs.icon(), x, y);
				g.fill(x, y, x + 16, y + 16, GHOST_FADE);
				if (bs.need() > 1) {
					countText(g, String.valueOf(bs.need()), x, y, GHOST_COUNT);
				}
			}
			return;
		}
		if (!bs.isShort()) {
			super.extractSlot(g, slot, mouseX, mouseY);
			return;
		}
		g.item(held, x, y);
		g.fill(x, y, x + 16, y + 16, SHORT_TINT);
		countText(g, String.valueOf(held.getCount()), x, y, SHORT_COUNT);
	}

	/** A stack count where vanilla draws it (bottom right of the 16 px item). */
	private void countText(GuiGraphicsExtractor g, String text, int x, int y, int color) {
		g.text(font, text, x + 19 - 2 - font.width(text), y + 6 + 3, color, true);
	}

	/** True for a player with infinite materials: tuner recipes are free (the server skips the bill too). */
	private boolean creative() {
		return minecraft != null && minecraft.player != null && minecraft.player.hasInfiniteMaterials();
	}

	private void drawDesign(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		List<TunerBill.Row> rows = shownRows();
		Optional<Identifier> hoveredMaterial = Optional.empty();
		int hoveredRow = billRowAt(mouseX, mouseY, rows.size());
		if (hoveredRow >= 0) {
			hoveredMaterial = rows.get(hoveredRow).material();
		}
		drawSwatches(g, palette.colors(), true, hoveredMaterial);
		drawPicker(g);
		// Always drawn: the popups are kept clear of these two windows ({@link #clearOfWindows}, the Load picker's place).
		g.fill(leftPos + 164, topPos + 20, leftPos + 230, topPos + 86, PreviewViewer.WELL);
		g.fill(leftPos + 234, topPos + 20, leftPos + 268, topPos + 54, PreviewViewer.WELL);
		// At real size, not the item atlas blown up (Voided's stars would show as blocks).
		ScaledGuiItems.draw(g, List.of(
			new ScaledGuiItems.Icon(previewPiece(ArmorSets.items(ArmorSets.FULL.get(armorIndex))[1]), leftPos + 165, topPos + 21, 4),
			new ScaledGuiItems.Icon(previewDust(), leftPos + 235, topPos + 21, 2)));
		// an empty bill slot's tooltip: the item it takes, have/need (a filled slot shows its stack's own)
		int emptySlot = billSlotAt(mouseX, mouseY);
		if (emptySlot >= 0 && !picker.isOpen()) {
			BillSlot bs = billSlot(emptySlot, ItemStack.EMPTY);
			if (!bs.icon().isEmpty()) {
				List<Component> lines = new ArrayList<>();
				lines.add(bs.icon().getHoverName());
				if (bs.need() > 0) {
					lines.add(Component.translatable("screen.trimsgalore.tuner.have", 0, bs.need()));
				}
				g.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
			}
		}
		int swatch = swatchAt(mouseX, mouseY);
		DustBill b = bill();
		if (swatch >= 0 && b != null && !picker.isOpen()) {
			g.setTooltipForNextFrame(font, List.of(shadeLine(swatch, b),
				Component.translatable("screen.trimsgalore.tuner.swatch.tooltip").withStyle(net.minecraft.ChatFormatting.GRAY)),
				Optional.empty(), mouseX, mouseY);
		}
	}

	/** "Shade 2: 60% Gold Ingot, 40% Copper Ingot" from the bill's pick for that shade. */
	private Component shadeLine(int shade, DustBill b) {
		List<Map.Entry<Identifier, Double>> parts = new ArrayList<>(b.picks().get(shade).entrySet());
		parts.sort((x, y) -> Double.compare(y.getValue(), x.getValue()));
		var line = Component.translatable("screen.trimsgalore.tuner.shade", shade).copy();
		for (int i = 0; i < parts.size(); i++) {
			Map.Entry<Identifier, Double> e = parts.get(i);
			Component name = TunerBill.materialItem(e.getKey()).map(item -> item.getDefaultInstance().getHoverName())
				.orElse(Component.literal(e.getKey().toString()));
			line.append(Component.literal((i == 0 ? " " : ", ") + Math.round(e.getValue() * 100) + "% ")).append(name);
		}
		return line;
	}

	private void drawSwatches(GuiGraphicsExtractor g, int[] colors, boolean interactive, Optional<Identifier> marking) {
		DustBill b = marking.isPresent() ? bill() : null;
		for (int i = 0; i < TunerPalette.SIZE; i++) {
			int x = leftPos + SW_X + i * SW_STEP;
			int y = topPos + SW_Y;
			boolean selected = interactive && palette.selected() == i;
			g.fill(x, y, x + 16, y + 16, selected ? 0xFFFFFFFF : 0xFF555555);
			g.fill(x + 1, y + 1, x + 15, y + 15, colors[i]);
			if (interactive && palette.pins().contains(i)) {
				g.fill(x + 1, y + 12, x + 15, y + 15, 0xFFFFFFFF);
				g.fill(x + 1, y + 11, x + 15, y + 12, 0xFF000000);
			}
			if (b != null && b.picks().get(i).containsKey(marking.get())) {
				g.fill(x + 1, y + 1, x + 15, y + 4, 0xFFFFFFFF);
				g.fill(x + 1, y + 4, x + 15, y + 5, 0xFF000000);
			}
		}
	}

	private void drawPicker(GuiGraphicsExtractor g) {
		int c = palette.color(palette.selected());
		if (hsv == null || TunerPalette.hsvToRgb(hsv[0], hsv[1], hsv[2]) != c) {
			hsv = TunerPalette.rgbToHsv(c); // the color changed outside the picker (load, adjust, undo, hex)
		}
		refreshSv(hsv[0]);
		g.blit(RenderPipelines.GUI_TEXTURED, svId, leftPos + SV_X, topPos + SV_Y, 0, 0, SV_SIZE, SV_SIZE, SV_SIZE, SV_SIZE);
		int cx = leftPos + SV_X + (int) Math.round(hsv[1] * (SV_SIZE - 1));
		int cy = topPos + SV_Y + (int) Math.round((1 - hsv[2]) * (SV_SIZE - 1));
		int mark = hsv[2] > 0.55 && hsv[1] < 0.6 ? 0xFF000000 : 0xFFFFFFFF;
		g.fill(cx - 2, cy - 2, cx + 3, cy - 1, mark);
		g.fill(cx - 2, cy + 2, cx + 3, cy + 3, mark);
		g.fill(cx - 2, cy - 1, cx - 1, cy + 2, mark);
		g.fill(cx + 2, cy - 1, cx + 3, cy + 2, mark);
		for (int i = 0; i < SV_SIZE; i++) {
			int y = topPos + SV_Y + i;
			g.fill(leftPos + HUE_X, y, leftPos + HUE_X + 8, y + 1, TunerPalette.hsvToRgb(i / (double) SV_SIZE * 360, 1, 1));
		}
		int hy = topPos + SV_Y + (int) Math.round(hsv[0] / 360 * (SV_SIZE - 1));
		g.fill(leftPos + HUE_X, hy - 1, leftPos + HUE_X + 8, hy + 2, 0xFF000000);
		g.fill(leftPos + HUE_X, hy, leftPos + HUE_X + 8, hy + 1, 0xFFFFFFFF);
	}

	/** The saturation/value square for {@code hue} as a texture (rebuilt when the hue changes). */
	private void refreshSv(double hue) {
		if (svTexture == null) {
			svId = TrimsGalore.id("tuner/picker");
			svTexture = new DynamicTexture(svId::toString, new NativeImage(SV_SIZE, SV_SIZE, false));
			minecraft.getTextureManager().register(svId, svTexture);
		}
		if (hue != svHue) {
			svHue = hue;
			NativeImage image = svTexture.getPixels();
			for (int py = 0; py < SV_SIZE; py++) {
				for (int px = 0; px < SV_SIZE; px++) {
					image.setPixel(px, py, TunerPalette.hsvToRgb(hue, px / (double) (SV_SIZE - 1), 1 - py / (double) (SV_SIZE - 1)));
				}
			}
			svTexture.upload();
		}
	}

	private void drawGlow(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int x = leftPos + GLOW_X;
		int y = topPos + GLOW_Y;
		boolean hover = mouseX >= x && mouseY >= y && mouseX < x + 20 && mouseY < y + 20;
		Identifier sprite = glow ? (hover ? CHECKBOX_ON_HOVER : CHECKBOX_ON) : (hover ? CHECKBOX_HOVER : CHECKBOX);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, 20, 20);
		int need = glowNeeds();
		g.text(font, Component.translatable("screen.trimsgalore.tuner.glow"), x + 24, y + 6, need > 0 ? 0xFF808080 : TEXT, false);
		if (need > 0) {
			g.fill(x, y, x + 20, y + 20, 0x80808080); // greyed
		}
		if (hover && !picker.isOpen()) {
			g.setTooltipForNextFrame(font, List.of(need > 0
				? Component.translatable("trimsgalore.knowledge.needed", need)
				: Component.translatable("screen.trimsgalore.tuner.glow.tooltip")), Optional.empty(), mouseX, mouseY);
		}
	}

	// ---- advanced page ----------------------------------------------------------------------------------

	/** One row of the advanced list: the timeline, the stop row, or a control. */
	private record Row(Object kind, int y, int h) {
	}

	/** The stop row: shade picker + Delete (34), then contrast and brightness rows (14 each) with the ramp preview. */
	private static final int STOPS_H = 34 + 2 + 14 + 2 + 14;
	private static final int SNAP_H = 14;
	private static final int ADJUST_Y = 36;
	private static final int ADJUST_ROW = 16;
	private static final int ADJUST_BTN_X = 92;
	private static final int ADJUST_PREVIEW_X = 132;

	private StyleEffect.Pulsing pulsing() {
		return style().map(s -> StyleSettings.apply(s.value().effect(), Optional.of(new StyleParams(values()))))
			.filter(e -> e instanceof StyleEffect.Pulsing).map(e -> (StyleEffect.Pulsing) e).orElse(null);
	}

	private List<Row> advRows() {
		List<Row> rows = new ArrayList<>();
		int y = 0;
		if (style().isEmpty()) {
			return rows;
		}
		StyleEffect effect = style().get().value().effect();
		if (effect instanceof StyleEffect.Pulsing && specs().containsKey("stops") && specs().containsKey("curve")) {
			rows.add(new Row("snap", y, SNAP_H));
			y += SNAP_H + 2;
			rows.add(new Row("timeline", y, TL_H));
			y += TL_H + 2;
			rows.add(new Row("stops", y, STOPS_H));
			y += STOPS_H + 2;
		}
		for (TunerControls.Ctl ctl : TunerControls.of(effect, specs())) {
			if (ctl instanceof TunerControls.ShadeRow sr && !values().getOrDefault(sr.whenParam(), new Value.Text("")).equals(new Value.Text(sr.whenWord()))) {
				continue;
			}
			rows.add(new Row(ctl, y, ctl.height()));
			y += ctl.height() + 2;
		}
		return rows;
	}

	private int contentHeight(List<Row> rows) {
		return rows.isEmpty() ? 0 : rows.getLast().y() + rows.getLast().h();
	}

	private void drawAdvanced(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		List<Row> rows = advRows();
		int content = contentHeight(rows);
		advScroll = Math.clamp(advScroll, 0, Math.max(0, content - ADV_H));
		int x0 = leftPos + ADV_X;
		int y0 = topPos + ADV_Y;
		g.enableScissor(x0, y0, x0 + ADV_W + 6, y0 + ADV_H);
		for (Row row : rows) {
			int y = y0 + row.y() - (int) advScroll;
			if (y + row.h() < y0 || y > y0 + ADV_H) {
				continue;
			}
			drawAdvRow(g, row, x0, y, mouseX, mouseY);
		}
		g.disableScissor();
		// scrollbar (vanilla scroller look)
		int sx = leftPos + ADV_X + ADV_W + 4;
		if (content > ADV_H) { // the scrollbar exists only when the list overflows
			g.fill(sx, y0, sx + 6, y0 + ADV_H, 0xFF000000);
			int th = Math.max(16, ADV_H * ADV_H / content);
			int ty = y0 + (int) ((ADV_H - th) * advScroll / (content - ADV_H));
			g.fill(sx, ty, sx + 6, ty + th, 0xFF808080);
			g.fill(sx, ty, sx + 5, ty + th - 1, 0xFFC0C0C0);
		}
	}

	private void drawAdvRow(GuiGraphicsExtractor g, Row row, int x, int y, int mouseX, int mouseY) {
		boolean hover = mouseX >= x && mouseX < x + ADV_W && mouseY >= y && mouseY < y + row.h()
			&& mouseY >= topPos + ADV_Y && mouseY < topPos + ADV_Y + ADV_H;
		switch (row.kind()) {
			case String s when s.equals("snap") -> drawButton(g, x, y, 60, SNAP_H,
				Component.translatable(snapOn ? "screen.trimsgalore.tuner.snap_on" : "screen.trimsgalore.tuner.snap_off"), true,
				hover && mouseX < x + 60);
			case String s when s.equals("timeline") -> drawTimeline(g, x, y);
			case String s when s.equals("stops") -> {
				g.text(font, Component.translatable("screen.trimsgalore.tuner.stop_shade"), x, y + 3, TEXT, false);
				List<Value.Pair> stops = pairs("stops");
				Value.Pair sel = selectedStop >= 0 && selectedStop < stops.size() ? stops.get(selectedStop) : null;
				for (int i = 0; i < 8; i++) {
					int bx = x + i * 18;
					g.fill(bx, y + 18, bx + 16, y + 34, sel != null && (int) sel.b() == i ? 0xFFFFFFFF : 0xFF555555);
					g.fill(bx + 1, y + 19, bx + 15, y + 33, sel == null ? dim(palette.color(i)) : palette.color(i));
				}
				drawButton(g, x + ADV_W - 40, y, 40, 14, Component.translatable("screen.trimsgalore.tuner.delete_stop"), sel != null,
					hover && mouseX >= x + ADV_W - 40 && mouseY >= y && mouseY < y + 14);
				boolean adjustable = sel != null && adjustableStops();
				for (int k = 0; k < 2; k++) {
					int ry = y + ADJUST_Y + k * ADJUST_ROW;
					int v = sel == null ? 0 : (int) (k == 0 ? sel.c() : sel.d());
					g.text(font, Component.translatable(k == 0 ? "screen.trimsgalore.tuner.stop_contrast" : "screen.trimsgalore.tuner.stop_brightness", v),
						x, ry + 3, adjustable ? TEXT : 0xFF808080, false);
					for (int sign = 0; sign < 2; sign++) {
						int bx = x + ADJUST_BTN_X + sign * 18;
						drawButton(g, bx, ry, 16, 14, Component.literal(sign == 0 ? "-" : "+"), adjustable,
							hover && mouseX >= bx && mouseX < bx + 16 && mouseY >= ry && mouseY < ry + 14);
					}
				}
				if (sel != null) {
					int[] ramp = SpecialPresets.rainbowPulse().stopRamp(TrimPalette.of(palette.colors()),
						new StyleEffect.Pulsing.Stop(sel.a(), (int) sel.b(), (int) sel.c(), (int) sel.d()));
					for (int i = 0; i < 8; i++) {
						int sx = x + ADJUST_PREVIEW_X + i * 7;
						g.fill(sx, y + ADJUST_Y, sx + 7, y + ADJUST_Y + 2 * ADJUST_ROW - 2, adjustable ? ramp[i] : dim(ramp[i]));
					}
				}
			}
			case TunerControls.Slider s -> {
				double v = number(s.param()) / s.scale();
				double f = s.max() > s.min() ? Math.clamp((v - s.min()) / (s.max() - s.min()), 0, 1) : 0;
				g.blitSprite(RenderPipelines.GUI_TEXTURED, hover ? SLIDER_HOVER : SLIDER, x, y, ADV_W, 20);
				g.blitSprite(RenderPipelines.GUI_TEXTURED, hover ? HANDLE_HOVER : HANDLE, x + (int) (f * (ADV_W - 8)), y, 8, 20);
				fitText(g, Component.translatable("screen.trimsgalore.tuner.value", label(s.label()), format(v)), x, y, ADV_W, 20, 0xFFFFFFFF);
			}
			case TunerControls.Cycle c -> {
				Value v = values().get(c.param());
				String word = c.choices().stream().filter(ch -> ch.value().equals(v)).map(TunerControls.Choice::word).findFirst()
					.orElse(c.choices().getFirst().word());
				drawButton(g, x, y, ADV_W, 20, Component.translatable("screen.trimsgalore.tuner.value", label(c.label()),
					Component.translatable("screen.trimsgalore.tuner.ctl." + c.label() + "." + word)), true, hover);
			}
			case TunerControls.ShadeRow r -> {
				g.text(font, label(r.label()), x, y + 5, TEXT, false);
				int shade = (int) number(r.param());
				for (int i = 0; i < 8; i++) {
					int bx = x + 92 + i * 12;
					g.fill(bx, y + 2, bx + 12, y + 14, shade == i ? 0xFFFFFFFF : 0xFF555555);
					g.fill(bx + 1, y + 3, bx + 11, y + 13, palette.color(i));
				}
			}
			case TunerControls.ShadePair p -> {
				g.text(font, label(p.label()), x, y + 3, TEXT, false);
				int bx = x + 92;
				int a = (int) number(p.a());
				int b = (int) number(p.b());
				for (int i = 0; i < 8; i++) {
					g.fill(bx + i * 8, y + 1, bx + i * 8 + 8, y + 12, palette.color(i));
				}
				g.outline(bx + a * 8, y + 1, 8, 11, 0xFFFFFFFF);
				g.fill(bx + b * 8 + 2, y + 4, bx + b * 8 + 6, y + 9, 0xFF000000);
				g.fill(bx + b * 8 + 3, y + 5, bx + b * 8 + 5, y + 8, 0xFFFFFFFF);
				g.text(font, a + "/" + b, bx + 68, y + 3, TEXT, false);
			}
			case TunerControls.Toggles t -> {
				g.text(font, label(t.label()), x, y, TEXT, false);
				for (int i = 0; i < t.switches().size(); i++) {
					int tx = x + (i % 2) * 94;
					int ty = y + 10 + (i / 2) * 6;
					boolean on = number(t.switches().get(i)) != 0;
					g.fill(tx, ty, tx + 5, ty + 5, 0xFF373737);
					g.fill(tx + 1, ty + 1, tx + 4, ty + 4, on ? 0xFFFFFFFF : 0xFF8B8B8B);
					g.pose().pushMatrix();
					g.pose().translate(tx + 8, ty);
					g.pose().scale(0.6f, 0.6f);
					g.text(font, Component.translatable("screen.trimsgalore.tuner.ctl." + t.switches().get(i)), 0, 0, TEXT, false);
					g.pose().popMatrix();
				}
			}
			default -> {
			}
		}
	}

	private void drawButton(GuiGraphicsExtractor g, int x, int y, int w, int h, Component text, boolean active, boolean hover) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, !active ? BUTTON_OFF : hover ? BUTTON_HOVER : BUTTON, x, y, w, h);
		fitText(g, text, x, y, w, h, active ? 0xFFFFFFFF : 0xFFA0A0A0);
	}

	/**
	 * Button text centered in a {@code w} x {@code h} button; text wider than the button scrolls back and forth inside
	 * it like vanilla's buttons (clipped to a 4 px inset, vanilla's period).
	 */
	private void fitText(GuiGraphicsExtractor g, Component text, int x, int y, int w, int h, int color) {
		int width = font.width(text);
		int ty = y + (h - 8) / 2;
		int inner = w - 8;
		if (width <= inner) {
			g.text(font, text, x + (w - width) / 2, ty, color, true);
			return;
		}
		int overflow = width - inner;
		double seconds = Util.getMillis() / 1000.0;
		double period = Math.max(overflow * 0.5, 3.0);
		double f = Math.sin(Math.PI / 2 * Math.cos(2 * Math.PI * seconds / period)) / 2 + 0.5;
		int offset = (int) Math.round(f * overflow);
		g.enableScissor(x + 4, y, x + w - 4, y + h);
		g.text(font, text, x + 4 - offset, ty, color, true);
		g.disableScissor();
	}

	private void center(GuiGraphicsExtractor g, Component text, int cx, int y, int color, boolean shadow) {
		g.text(font, text, cx - font.width(text) / 2, y, color, shadow);
	}

	private static int dim(int argb) {
		int r = ((argb >> 16) & 0xFF) / 4 + 140;
		int gr = ((argb >> 8) & 0xFF) / 4 + 140;
		int b = (argb & 0xFF) / 4 + 140;
		return 0xFF000000 | r << 16 | gr << 8 | b;
	}

	private static Component label(String key) {
		return Component.translatable("screen.trimsgalore.tuner.ctl." + key);
	}

	private static String format(double v) {
		String s = String.format(java.util.Locale.ROOT, "%.2f", v);
		return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
	}

	private double number(String param) {
		return values().get(param) instanceof Value.Num n ? n.value() : 0;
	}

	private List<Value.Pair> pairs(String param) {
		return values().get(param) instanceof Value.Pairs p ? p.pairs() : List.of();
	}

	/** The curve points being edited: the explicit list, or the standard points it starts from. */
	private List<double[]> curvePoints() {
		List<Value.Pair> c = pairs("curve");
		List<double[]> out = new ArrayList<>();
		if (c.isEmpty()) {
			out.add(new double[] {0, 0});
			out.add(new double[] {0.5, -1});
		} else {
			c.forEach(p -> out.add(new double[] {p.a(), p.b()}));
		}
		return out;
	}

	/** The stops as {u, shade, con, bri}. */
	private List<double[]> stopPoints() {
		List<double[]> out = new ArrayList<>();
		pairs("stops").forEach(p -> out.add(new double[] {p.a(), p.b(), p.c(), p.d()}));
		return out;
	}

	/** Per-stop contrast / brightness only apply in color mode (Pulsing "fade between colors"). */
	private boolean adjustableStops() {
		StyleEffect.Pulsing e = pulsing();
		return e != null && e.fade();
	}

	private void writePairs(String param, List<double[]> list) {
		List<double[]> sorted = new ArrayList<>(list);
		sorted.sort(Comparator.comparingDouble(p -> p[0]));
		values().put(param, new Value.Pairs(sorted.stream()
			.map(p -> p.length > 3 ? new Value.Pair(p[0], p[1], p[2], p[3]) : new Value.Pair(p[0], p[1])).toList()));
	}

	private void drawTimeline(GuiGraphicsExtractor g, int x, int y) {
		StyleEffect.Pulsing e = pulsing();
		g.fill(x, y, x + TL_W, y + TL_H, 0xFF1B1B1B);
		if (e == null) {
			return;
		}
		TrimPalette pal = TrimPalette.of(palette.colors());
		RainbowPulse pulse = SpecialPresets.rainbowPulse();
		int xw = TL_W - 2 * TL_X0;
		for (int c = 0; c < xw; c++) {
			double u = c / (double) xw;
			int[] cp = pulse.colorsAt(pal, u, e);
			int[] rp = RainbowPulse.slideAt(cp, u, e);
			for (int i = 0; i < 8; i++) {
				g.fill(x + TL_X0 + c, y + TL_BAND + i, x + TL_X0 + c + 1, y + TL_BAND + i + 1, cp[i]);
				g.fill(x + TL_X0 + c, y + TL_STRIP + i, x + TL_X0 + c + 1, y + TL_STRIP + i + 1, rp[i]);
			}
		}
		List<double[]> stops = stopPoints();
		for (int i = 0; i < stops.size(); i++) {
			int sx = x + ux(stops.get(i)[0]);
			int sy = y + TL_BAND + 9;
			boolean on = i == selectedStop;
			g.fill(sx - 2, sy, sx + 3, sy + 3, on ? 0xFFFFFFFF : 0xFF000000);
			g.fill(sx - 1, sy + 1, sx + 2, sy + 2, palette.color((int) stops.get(i)[1]));
			if (on) {
				g.fill(sx, sy - 1, sx + 1, sy, 0xFFFFFFFF);
			}
		}
		for (double v : new double[] {0, -0.5, -1}) {
			int gy = y + vy(v);
			g.fill(x + TL_X0, gy, x + TL_X0 + xw, gy + 1, 0xFF3A3A3A);
		}
		Integer py = null;
		for (int c = 0; c < xw; c++) {
			int cy = vy(RainbowPulse.curveAt(c / (double) (xw - 1), e));
			int a = py == null ? cy : py + Integer.signum(cy - py);
			g.fill(x + TL_X0 + c, y + Math.min(a, cy), x + TL_X0 + c + 1, y + Math.max(a, cy) + 1, 0xFF7B84B8);
			py = cy;
		}
		for (double[] p : curvePoints()) {
			int cx = x + ux(p[0]);
			int cy = y + vy(p[1]);
			g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFF000000);
			g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFE0E0E0);
		}
		double t = StyleRenderer.clientTime();
		double u = ((t / e.periodTicks()) % 1 + 1) % 1;
		g.fill(x + ux(u), y, x + ux(u) + 1, y + TL_H, 0xFFFFD84A);
	}

	private static int ux(double u) {
		return (int) Math.round(TL_X0 + u * (TL_W - 2 * TL_X0 - 1));
	}

	private static int vy(double v) {
		return (int) Math.round(TL_TOP - v * (TL_BOT - TL_TOP));
	}

	private static double uOf(double x) {
		return Math.min(StyleEffect.Pulsing.MAX_U, Math.clamp((x - TL_X0) / (TL_W - 2 * TL_X0), 0, 1));
	}

	private static double vOf(double y) {
		return Math.max(-1, Math.min(0, (TL_TOP - y) / (TL_BOT - TL_TOP)));
	}

	// ---- input ------------------------------------------------------------------------------------------

	private int swatchAt(double mx, double my) {
		if (page != Page.MAIN) {
			return -1;
		}
		for (int i = 0; i < 8; i++) {
			int x = leftPos + SW_X + i * SW_STEP;
			int y = topPos + SW_Y;
			if (mx >= x && my >= y && mx < x + 16 && my < y + 16) {
				return i;
			}
		}
		return -1;
	}

	/** The empty, laid-out ingredient slot under the point, or -1. */
	private int billSlotAt(double mx, double my) {
		int row = billRowAt(mx, my, menu.layoutItems().size());
		return row >= 0 && menu.ingredients().getItem(row).isEmpty() ? row : -1;
	}

	private int billRowAt(double mx, double my, int rows) {
		for (int i = 0; i < rows; i++) {
			int x = leftPos + BILL_X + (i % BILL_PER_ROW) * 18;
			int y = topPos + BILL_Y + (i / BILL_PER_ROW) * 18;
			if (mx >= x && my >= y && mx < x + 18 && my < y + 18) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (picker.mouseClicked(font, event.x(), event.y(), event.button() == InputConstants.MOUSE_BUTTON_LEFT)) {
			return true;
		}
		if (viewer.mouseClicked(event, doubleClick)) {
			if (viewer.dragging()) {
				setFocused(null);
			}
			return true;
		}
		double mx = event.x();
		double my = event.y();
		int button = event.button();
		if (page == Page.ADVANCED) {
			if (advancedClick(mx, my, button, doubleClick)) {
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}
		if (styleButton.visible && styleButton.active && button == InputConstants.MOUSE_BUTTON_RIGHT && styleButton.isMouseOver(mx, my)) {
			UiSounds.click();
			cycleStyle(-1);
			return true;
		}
		if (button == InputConstants.MOUSE_BUTTON_LEFT && mx >= leftPos + GLOW_X && my >= topPos + GLOW_Y && mx < leftPos + GLOW_X + 20 && my < topPos + GLOW_Y + 20) {
			if (glowNeeds() == 0 || glow) { // a locked box can still be switched off (a loaded setting)
				glow = !glow;
				UiSounds.click();
			}
			return true;
		}
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			int swatch = swatchAt(mx, my);
			if (swatch >= 0) {
				long now = Util.getMillis();
				if (swatch == lastSwatch && now - lastSwatchTime < 400) {
					palette.togglePin(swatch);
					lastSwatch = -1;
				} else {
					lastSwatch = swatch;
					lastSwatchTime = now;
				}
				palette.select(swatch);
				hsv = null;
				UiSounds.click();
				return true;
			}
			if (inRect(mx, my, SV_X, SV_Y, SV_SIZE, SV_SIZE)) {
				dragTarget = 0;
				pickerDrag(mx, my);
				return true;
			}
			if (inRect(mx, my, HUE_X, SV_Y, 8, SV_SIZE)) {
				dragTarget = 1;
				pickerDrag(mx, my);
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	private boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= leftPos + x && my >= topPos + y && mx < leftPos + x + w && my < topPos + y + h;
	}

	private void pickerDrag(double mx, double my) {
		if (hsv == null) {
			hsv = TunerPalette.rgbToHsv(palette.color(palette.selected()));
		}
		double fx = Math.clamp((mx - leftPos - (dragTarget == 0 ? SV_X : HUE_X)) / (dragTarget == 0 ? SV_SIZE : 8), 0, 1);
		double fy = Math.clamp((my - topPos - SV_Y) / SV_SIZE, 0, 1);
		UiSounds.tick((float) fy);
		if (dragTarget == 0) {
			hsv = new double[] {hsv[0], fx, 1 - fy};
		} else {
			hsv = new double[] {Math.min(359.9, fy * 360), hsv[1], hsv[2]};
		}
		palette.setColor(TunerPalette.hsvToRgb(hsv[0], hsv[1], hsv[2]), Util.getMillis());
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (viewer.mouseDragged(dx, dy)) {
			return true;
		}
		if (dragTarget == 0 || dragTarget == 1) {
			pickerDrag(event.x(), event.y());
			return true;
		}
		if (dragTarget == 2 && dragRef != null) {
			timelineDrag(event.x(), event.y());
			return true;
		}
		if (dragTarget == 3 && dragRow >= 0) {
			sliderAt(event.x());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (viewer.mouseReleased()) {
			return true;
		}
		if (dragTarget >= 0) {
			if (dragTarget >= 2) {
				UiSounds.click(); // sliders and timeline click once, on release (like vanilla); the picker ticks while dragged
			}
			dragTarget = -1;
			dragRef = null;
			dragRow = -1;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		if (picker.mouseScrolled(mx, my, scrollY)) {
			return true;
		}
		if (viewer.mouseScrolled(mx, my, scrollY)) {
			return true;
		}
		if (page == Page.ADVANCED && inRect(mx, my, ADV_X, ADV_Y, ADV_W + 8, ADV_H)) {
			advScroll -= scrollY * 12;
			return true;
		}
		return super.mouseScrolled(mx, my, scrollX, scrollY);
	}

	@Override
	public void mouseMoved(double mx, double my) {
		super.mouseMoved(mx, my);
		modifyHover = modifyButton != null && modifyButton.visible && modifyButton.isMouseOver(mx, my);
	}

	/** The advanced list row at a screen position (scroll applied), or null. */
	private Row advRowAt(double mx, double my) {
		if (!inRect(mx, my, ADV_X, ADV_Y, ADV_W, ADV_H)) {
			return null;
		}
		double ly = my - topPos - ADV_Y + advScroll;
		for (Row row : advRows()) {
			if (ly >= row.y() && ly < row.y() + row.h()) {
				return row;
			}
		}
		return null;
	}

	private int advRowTop(Row row) {
		return topPos + ADV_Y + row.y() - (int) advScroll;
	}

	private boolean advancedClick(double mx, double my, int button, boolean doubleClick) {
		Row row = advRowAt(mx, my);
		if (row == null) {
			return false;
		}
		int x = leftPos + ADV_X;
		int y = advRowTop(row);
		double lx = mx - x;
		double ly = my - y;
		switch (row.kind()) {
			case String s when s.equals("snap") -> {
				if (lx < 60 && button == InputConstants.MOUSE_BUTTON_LEFT) {
					snapOn = !snapOn;
					UiSounds.click();
				}
				return true;
			}
			case String s when s.equals("timeline") -> {
				timelineClick(lx, ly, doubleClick);
				return true;
			}
			case String s when s.equals("stops") -> {
				List<double[]> stops = stopPoints();
				if (ly < 14 && lx >= ADV_W - 40 && lx < ADV_W && selectedStop >= 0 && selectedStop < stops.size()) {
					stops.remove(selectedStop);
					selectedStop = -1;
					writePairs("stops", stops);
					UiSounds.click();
				} else if (ly >= 18 && ly < 34 && lx >= 0 && lx < 8 * 18 && selectedStop >= 0 && selectedStop < stops.size()) {
					stops.get(selectedStop)[1] = (int) (lx / 18);
					writePairs("stops", stops);
					UiSounds.click();
				} else if (ly >= ADJUST_Y && selectedStop >= 0 && selectedStop < stops.size() && adjustableStops()) {
					int k = (int) ((ly - ADJUST_Y) / ADJUST_ROW);
					int sign = (int) ((lx - ADJUST_BTN_X) / 18);
					if (k < 2 && ly - ADJUST_Y - k * ADJUST_ROW < 14 && lx >= ADJUST_BTN_X && sign < 2 && (lx - ADJUST_BTN_X) - sign * 18 < 16) {
						double[] stop = stops.get(selectedStop);
						int step = (sign == 0 ? -1 : 1) * (hasShiftDown() ? 4 : 1);
						stop[2 + k] = Math.clamp((int) stop[2 + k] + step, -StyleEffect.Pulsing.Stop.MAX_ADJUST, StyleEffect.Pulsing.Stop.MAX_ADJUST);
						writePairs("stops", stops);
						UiSounds.click();
					}
				}
				return true;
			}
			case TunerControls.Slider s -> {
				dragTarget = 3;
				dragRow = advRows().indexOf(row);
				sliderAt(mx);
				return true;
			}
			case TunerControls.Cycle c -> {
				Value v = values().get(c.param());
				int i = 0;
				for (int k = 0; k < c.choices().size(); k++) {
					if (c.choices().get(k).value().equals(v)) {
						i = k;
					}
				}
				boolean wasFade = values().get("mode") instanceof Value.Text t && "fade".equals(t.value());
				i = Math.floorMod(i + (button == InputConstants.MOUSE_BUTTON_RIGHT ? -1 : 1), c.choices().size());
				values().put(c.param(), c.choices().get(i).value());
				if ("mode".equals(c.param()) && !wasFade && new Value.Text("fade").equals(c.choices().get(i).value())) {
					values().putAll(TunerPresets.fadeLayout()); // slide -> colors: one stop and dip per shade (workbench)
					selectedStop = -1;
				}
				UiSounds.click();
				return true;
			}
			case TunerControls.ShadeRow r -> {
				int i = (int) ((lx - 92) / 12);
				if (lx >= 92 && i >= 0 && i < 8) {
					values().put(r.param(), new Value.Num(i));
					UiSounds.click();
				}
				return true;
			}
			case TunerControls.ShadePair p -> {
				int i = (int) ((lx - 92) / 8);
				if (lx >= 92 && i >= 0 && i < 8) {
					double a = number(p.a());
					double b = number(p.b());
					values().put(Math.abs(a - i) <= Math.abs(b - i) ? p.a() : p.b(), new Value.Num(i));
					UiSounds.click();
				}
				return true;
			}
			case TunerControls.Toggles t -> {
				int col = lx >= 94 ? 1 : 0;
				int line = ly >= 16 ? 1 : 0;
				int i = line * 2 + col;
				if (ly >= 10 && i < t.switches().size()) {
					String name = t.switches().get(i);
					values().put(name, new Value.Num(number(name) != 0 ? 0 : 1));
					UiSounds.click();
				}
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	private void sliderAt(double mx) {
		List<Row> rows = advRows();
		if (dragRow < 0 || dragRow >= rows.size() || !(rows.get(dragRow).kind() instanceof TunerControls.Slider s)) {
			return;
		}
		double f = Math.clamp((mx - leftPos - ADV_X - 4) / (ADV_W - 8), 0, 1);
		double v = s.min() + f * (s.max() - s.min());
		v = s.min() + Math.round((v - s.min()) / s.step()) * s.step();
		v = Math.clamp(v, s.min(), s.max());
		values().put(s.param(), new Value.Num(Math.round(v * s.scale() * 1e6) / 1e6));
	}

	private void timelineClick(double x, double y, boolean doubleClick) {
		List<double[]> stops = stopPoints();
		List<double[]> curve = curvePoints();
		int xw = TL_W - 2 * TL_X0;
		if (doubleClick) {
			if (y < TL_STRIP) {
				int i = hitStop(stops, x, xw);
				if (i >= 0) {
					stops.remove(i);
					selectedStop = -1;
					writePairs("stops", stops);
					UiSounds.click();
				}
			} else {
				int i = hitPoint(curve, x, y, xw);
				if (i >= 0 && curve.size() > 1) {
					curve.remove(i);
					writePairs("curve", curve);
					UiSounds.click();
				}
			}
			return;
		}
		double u = uOf(x);
		if (y < TL_STRIP) {
			int i = hitStop(stops, x, xw);
			if (i < 0) {
				if (stops.size() >= StyleEffect.Pulsing.MAX_POINTS) {
					return;
				}
				int shade = palette.selected();
				if (!stops.isEmpty()) { // the color showing there (advSeg step)
					double[] at = stops.getLast();
					for (double[] s : stops) {
						if (s[0] <= u) {
							at = s;
						}
					}
					shade = (int) at[1];
				}
				double[] s = {u, shade, 0, 0};
				stops.add(s);
				stops.sort(Comparator.comparingDouble(p -> p[0]));
				i = stops.indexOf(s);
				values().put("mode", new Value.Text("fade"));
			}
			selectedStop = i;
			writePairs("stops", stops);
			dragTarget = 2;
			dragIsPoint = false;
			dragRef = stops.get(i).clone();
		} else if (y > TL_TOP - 5) {
			int i = hitPoint(curve, x, y, xw);
			if (i < 0) {
				if (curve.size() >= StyleEffect.Pulsing.MAX_POINTS) {
					return;
				}
				curve.add(new double[] {u, vOf(y)});
				curve.sort(Comparator.comparingDouble(p -> p[0]));
				i = curve.indexOf(curve.stream().filter(p -> p[0] == u).findFirst().orElse(curve.getFirst()));
			}
			writePairs("curve", curve);
			dragTarget = 2;
			dragIsPoint = true;
			dragRef = curve.get(i).clone();
		}
	}

	private void timelineDrag(double mx, double my) {
		Row row = advRows().stream().filter(r -> "timeline".equals(r.kind())).findFirst().orElse(null);
		if (row == null) {
			return;
		}
		double x = mx - leftPos - ADV_X;
		double y = my - advRowTop(row);
		List<double[]> list = dragIsPoint ? curvePoints() : stopPoints();
		int i = -1;
		for (int k = 0; k < list.size(); k++) {
			if (list.get(k)[0] == dragRef[0] && list.get(k)[1] == dragRef[1]) {
				i = k;
			}
		}
		if (i < 0) {
			return;
		}
		double[] ref = list.get(i);
		boolean free = !snapOn || net.minecraft.client.Minecraft.getInstance().hasAltDown();
		int xw = TL_W - 2 * TL_X0;
		List<double[]> targets = dragIsPoint ? stopPoints() : curvePoints(); // a point snaps its time to a stop and vice versa
		double[] us = targets.stream().mapToDouble(q -> TL_X0 + q[0] * xw).toArray();
		ref[0] = uOf(TimelineSnap.snap(x, us, SNAP_U_RADIUS, free));
		if (dragIsPoint) {
			double[] vs = new double[list.size() - 1];
			for (int k = 0, n = 0; k < list.size(); k++) {
				if (k != i) {
					vs[n++] = TL_TOP - list.get(k)[1] * (TL_BOT - TL_TOP);
				}
			}
			ref[1] = vOf(TimelineSnap.snap(y, vs, SNAP_V_RADIUS, free));
		}
		dragRef = ref.clone();
		list.sort(Comparator.comparingDouble(p -> p[0]));
		if (!dragIsPoint) {
			selectedStop = list.indexOf(ref);
		}
		writePairs(dragIsPoint ? "curve" : "stops", list);
	}

	/** Snap radii (pixels) = the hit radii of a stop and a point. */
	private static final double SNAP_U_RADIUS = 3;
	private static final double SNAP_V_RADIUS = 4;

	private static int hitStop(List<double[]> stops, double x, int xw) {
		for (int i = 0; i < stops.size(); i++) {
			if (Math.abs(TL_X0 + stops.get(i)[0] * xw - x) < 3) {
				return i;
			}
		}
		return -1;
	}

	private static int hitPoint(List<double[]> curve, double x, double y, int xw) {
		for (int i = 0; i < curve.size(); i++) {
			double[] p = curve.get(i);
			if (Math.hypot(TL_X0 + p[0] * xw - x, TL_TOP - p[1] * (TL_BOT - TL_TOP) - y) < 4) {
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
			if (page == Page.ADVANCED) {
				setPage(Page.MAIN);
				return true;
			}
			minecraft.player.closeContainer();
			return true;
		}
		return hexBox.keyPressed(event) || hexBox.canConsumeInput() || super.keyPressed(event);
	}

	/** Puts back what the last tuner session left (a dust placed in the slot afterwards still replaces it via loadDust). */
	private void restoreMemory(io.github.mackle449.trimsgalore.client.GuiMemory.Tuner m) {
		palette.restore(m.palette());
		count = Math.max(1, Math.min(m.count(), maxCount()));
		int i = m.style().isEmpty() ? 0 : -1;
		for (int k = 0; k < styles.size() && m.style().isPresent(); k++) {
			if (styles.get(k).flatMap(Holder::unwrapKey).map(ResourceKey::identifier).equals(m.style())) {
				i = k;
			}
		}
		if (i >= 0) { // a style that no longer exists: keep palette and count, skip the style-specific state
			styleIndex = i;
			glow = m.glow();
			advanced.clear();
			advanced.putAll(io.github.mackle449.trimsgalore.client.GuiMemory.deepCopy(m.advanced()));
			advancedOn.clear();
			advancedOn.addAll(m.advancedOn());
		}
		hsv = null;
		viewer.setOpen(m.view3d());
		viewer.setWalking(m.walk());
		m.picks().ifPresent(p -> {
			armorIndex = Math.max(0, Math.min(p.armor(), ArmorSets.FULL.size() - 1));
			for (int k = 0; k < patterns.size() && p.pattern().isPresent(); k++) {
				if (patterns.get(k).unwrapKey().map(ResourceKey::identifier).equals(p.pattern())) {
					patternIndex = k;
				}
			}
		});
	}

	@Override
	public void removed() {
		io.github.mackle449.trimsgalore.client.GuiMemory.rememberTuner(new io.github.mackle449.trimsgalore.client.GuiMemory.Tuner(
			palette.memory(), styleId(), glow, count, advanced, advancedOn, viewer.open(), viewer.walking(),
			Optional.of(new io.github.mackle449.trimsgalore.client.GuiMemory.Picks(armorIndex,
				patterns.isEmpty() ? Optional.empty() : patterns.get(patternIndex).unwrapKey().map(ResourceKey::identifier)))));
		super.removed();
		if (svTexture != null) {
			minecraft.getTextureManager().release(svId);
			svTexture = null;
		}
	}

	// ---- test hooks (client GameTests) ------------------------------------------------------------------

	/** Test hook: the palette editor. */
	public TunerPalette tunerPalette() {
		return palette;
	}

	/** Test hook: the Glow checkbox. */
	public void testSetGlow(boolean on) {
		glow = on;
	}

	/** Test hook: opens the Advanced page for the current style. */
	public void testOpenAdvanced() {
		openAdvanced();
	}

	/** Test hook: selects the style with this id path (e.g. "pulsing"). */
	public void testSelectStyle(String path) {
		for (int i = 0; i < styles.size(); i++) {
			if (styles.get(i).flatMap(Holder::unwrapKey).map(k -> k.identifier().getPath().equals(path)).orElse(false)) {
				styleIndex = i;
			}
		}
	}

	/** Test hook: sets an advanced value of the current style. */
	public void testSetValue(String param, Value value) {
		values().put(param, value);
	}

	/** Test hook: the screen position of a bill row's slot center. */
	public double[] billRowCenter(int i) {
		return new double[] {leftPos + BILL_X + (i % BILL_PER_ROW) * 18 + 9, topPos + BILL_Y + (i / BILL_PER_ROW) * 18 + 9};
	}

	/** Test hook: the screen position of the style button's center. */
	public double[] styleButtonCenter() {
		return new double[] {styleButton.getX() + styleButton.getWidth() / 2.0, styleButton.getY() + styleButton.getHeight() / 2.0};
	}

	/** Test hook: the screen position of the Blend button's center. */
	public double[] blendButtonCenter() {
		return new double[] {blendButton.getX() + blendButton.getWidth() / 2.0, blendButton.getY() + blendButton.getHeight() / 2.0};
	}

	/** Test hook: the screen position of a swatch center. */
	public double[] swatchCenter(int i) {
		return new double[] {leftPos + SW_X + i * SW_STEP + 8, topPos + SW_Y + 8};
	}

	/** Test hook: opens (or closes) the Load... picker. */
	public void testSetLoadOpen(boolean open) {
		if (open != (picker.isOpen() && pickerKind == PickerKind.LOAD)) {
			pickLoad();
		}
	}

	/** Test hook: the dust count. */
	public void testSetCount(int n) {
		count = Math.max(1, Math.min(n, maxCount()));
	}

	/** Test hook: the screen position of a Load picker cell's center (Materials tab). */
	public double[] loadCellCenter(int i) {
		return picker.cellCenter(i);
	}

	/** Test hook: the style shown now (empty = None). */
	public Optional<Identifier> testStyleId() {
		return styleId();
	}

	/** Test hook: the item list the bill slots are laid out for (what was sent to the server). */
	public List<Item> testLayout() {
		return menu.layoutItems();
	}

	/** Test hook: the rows shown in the bill. */
	public List<TunerBill.Row> testBillRows() {
		return shownRows();
	}

	/** Test hook: the craft button's state. */
	public boolean testCraftActive() {
		syncWidgets();
		return craftButton.active;
	}
}
