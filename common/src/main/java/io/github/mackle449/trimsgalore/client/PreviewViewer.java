package io.github.mackle449.trimsgalore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.mackle449.trimsgalore.client.station.WalkCycle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.armorstand.ArmorStandArmorModel;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The one 3D viewer every GUI armor preview uses (Trimming Station, Dust Tuner; user, 2026-12-02: all in-game 3D UI
 * is consistent): a panel beside the GUI ({@link ViewerLayout}; over it if there is no room) with a beveled well, the
 * preview armor stand in an orbit view (drag = yaw/pitch, wheel = zoom) with its arms shown, and the 3D, Reset and
 * Walk buttons. A screen owns one, forwards its mouse input and calls {@link #draw}; it keeps its own 3D toggle
 * state in {@link GuiMemory}.
 *
 * <p>The view poses the stand exactly as vanilla's GUI entity renderer does (orthographic, {@code size} GUI pixels per
 * block, y down), so a screen's {@link Overlay} (the station's texel outline) can project the same armor models onto
 * the drawn texels. Space names: "entity" = after the living-entity transform (feet at the origin, y up, blocks);
 * the view rotates entity space about {@link #focus}, the framed center.
 *
 * <p>Walk: the stand's limbs follow {@link WalkCycle} from smooth time. The poses go on the stand, so one render state
 * per frame poses both the drawn stand and the armor models an overlay reads. The stand is redressed only when the
 * screen's key changes.
 */
public final class PreviewViewer {
	public static final float DEFAULT_YAW = 30.0f;
	public static final float DEFAULT_PITCH = 15.0f;
	public static final float MAX_PITCH = 80.0f;
	public static final float MIN_ZOOM = 0.35f;
	public static final float MAX_ZOOM = 4.0f;
	/** The dark well behind the stand (and the station's drawing areas). */
	public static final int WELL = 0xFF2A2A30;
	private static final int PANEL = 0xFFC6C6C6;
	private static final int PANEL_LIGHT = 0xFFFFFFFF;
	private static final int PANEL_DARK = 0xFF555555;
	/** Degrees per GUI pixel of drag. */
	private static final float DRAG_SPEED = 0.8f;
	/** Zoom factor per wheel notch. */
	private static final float WHEEL_STEP = 1.15f;
	/** Share of the view the framed piece fills. */
	private static final float FILL = 0.85f;
	/** Boots: the lower share of the leg boxes framed (the rest of the leg is bare). */
	private static final float BOOTS_SHARE = 0.45f;
	/** The entity renderer's model offset ({@code LivingEntityRenderer}: models hang 1.501 blocks above the feet). */
	private static final float MODEL_Y = -1.501f;

	/** What an {@link Overlay} gets: the posed stand and the exact view it was drawn with. */
	public record View(ArmorStandRenderState state, ArmorModelSet<ArmorStandArmorModel> models, int x0, int y0, int x1, int y1,
		float size, Vector3f translation, Quaternionf rotation) {
		/** The pose that maps a piece model's own space to the GUI, as the stand is drawn. */
		public PoseStack modelPose() {
			PoseStack pose = new PoseStack();
			// GUI entity renderer: box center, size per block (z flipped), its translation and rotation, then the entity.
			pose.translate((x0 + x1) / 2.0f, (y0 + y1) / 2.0f, 0.0f);
			pose.scale(size, size, -size);
			pose.translate(translation.x, translation.y, translation.z);
			pose.rotate(rotation);
			entityTransform(pose);
			return pose;
		}
	}

	/** A screen's extra drawing over the stand (the station's hover outline). */
	@FunctionalInterface
	public interface Overlay {
		void draw(GuiGraphicsExtractor g, View view);
	}

	private final PreviewStand stand = new PreviewStand();
	private ArmorModelSet<ArmorStandArmorModel> models;
	private Object dressedKey;
	private Object dressedLevel;

	private float yaw = DEFAULT_YAW;
	private float pitch = DEFAULT_PITCH;
	private float zoom = 1.0f;
	/** True once the framing fits {@link #framedPiece} and the box size (false = reframe at the next draw). */
	private boolean framed;
	private EquipmentSlot framedPiece;
	private int framedW;
	private int framedH;
	private final Vector3f focus = new Vector3f();
	private float baseSize = 40.0f;
	private boolean walking;

	private boolean open;
	private boolean dragging;
	private int panelX;
	private int panelW = ViewerLayout.PANEL_W;
	private int top;
	private int imageHeight;
	private int guiLeft;
	private int imageWidth;
	private Button resetButton;
	private Button walkButton;
	private Button closeButton;
	private final List<Button> toggles = new ArrayList<>();
	private int screenWidth;
	private int screenHeight;

	/** A picker button the screen puts in a bottom corner of the well: its icon, tooltip and click (shown only while the panel is open). */
	public record Corner(Supplier<ItemStack> icon, Supplier<Component> tip, Runnable onClick) {
	}

	private final IconButton[] cornerButtons = new IconButton[2];
	private final Corner[] cornerSpecs = new Corner[2];
	private final Component[] cornerTips = new Component[2];

	// ---- state ------------------------------------------------------------------------------------------

	/** The panel is open (the screen remembers it per session in {@link GuiMemory}). */
	public boolean open() {
		return open;
	}

	public void setOpen(boolean open) {
		this.open = open;
		dragging = false;
	}

	public boolean walking() {
		return walking;
	}

	public void setWalking(boolean walking) {
		this.walking = walking;
	}

	/** Back to the default view. */
	public void reset() {
		yaw = DEFAULT_YAW;
		pitch = DEFAULT_PITCH;
		zoom = 1.0f;
		framed = false;
	}

	public boolean dragging() {
		return dragging;
	}

	// ---- widgets and placement --------------------------------------------------------------------------

	/**
	 * Places the panel for a screen whose own {@code super.init()} left its GUI at {@code leftPos}, and creates the
	 * Reset and Walk buttons ({@code addWidget}: not renderable, {@link #draw} draws them above the panel). Returns the
	 * GUI's left edge to use: moved left when the open panel fits beside it.
	 */
	public int init(int screenWidth, int leftPos, int imageWidth, int topPos, int imageHeight, Consumer<Button> addWidget) {
		this.imageWidth = imageWidth;
		this.screenWidth = screenWidth;
		this.screenHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
		this.top = topPos;
		this.imageHeight = imageHeight;
		guiLeft = ViewerLayout.guiLeft(screenWidth, imageWidth, leftPos, open);
		panelX = ViewerLayout.panelX(screenWidth, guiLeft, imageWidth);
		panelW = ViewerLayout.panelWidth(screenWidth, imageWidth);
		toggles.clear();
		boolean overlaid = open && ViewerLayout.overlays(panelX, guiLeft, imageWidth);
		int[] row = ViewerLayout.buttonRow(panelW, overlaid);
		int by = topPos + ViewerLayout.RESET_Y;
		resetButton = Button.builder(Component.translatable("screen.trimsgalore.station.view3d.reset"), b -> reset())
			.bounds(panelX + row[0], by, row[1], ViewerLayout.BUTTON_H).build();
		walkButton = Button.builder(Component.empty(), b -> walking = !walking)
			.bounds(panelX + row[2], by, row[3], ViewerLayout.BUTTON_H).build();
		// Over the GUI the panel hides the toggle: this closes it (the GUI never moved, so no relayout).
		closeButton = Button.builder(Component.translatable("screen.trimsgalore.station.view3d.off"), b -> setOpen(false))
			.bounds(panelX + row[4], by, Math.max(row[5], 1), ViewerLayout.BUTTON_H).build();
		addWidget.accept(resetButton);
		addWidget.accept(walkButton);
		addWidget.accept(closeButton);
		return guiLeft;
	}

	/**
	 * Puts the screen's picker buttons in the well's bottom-left and bottom-right corners (either may be null); call
	 * after {@link #init}. They are drawn over the model and hidden with the panel.
	 */
	public void corners(Corner left, Corner right) {
		Corner[] specs = {left, right};
		for (int i = 0; i < 2; i++) {
			cornerSpecs[i] = specs[i];
			cornerTips[i] = null;
			if (specs[i] == null) {
				cornerButtons[i] = null;
				continue;
			}
			Corner spec = specs[i];
			int[] box = ViewerLayout.cornerBox(panelW, i == 1);
			cornerButtons[i] = new IconButton(panelX + box[0], top + box[1], box[2], b -> spec.onClick().run());
		}
	}

	/** A corner button's box in screen coordinates {x, y, w, h} (for the picker's anchor). */
	public int[] cornerBox(boolean right) {
		int[] box = ViewerLayout.cornerBox(panelW, right);
		return new int[] {panelX + box[0], top + box[1], box[2], box[2]};
	}

	/**
	 * The "3D: On/Off" button that opens and closes the panel, at the one spot every screen uses
	 * ({@link ViewerLayout#toggleX}); {@code relayout} runs after (the screen rebuilds its widgets, since opening moves
	 * the GUI). Call after {@link #init}; the screen adds it as a renderable widget.
	 */
	public Button toggleButton(Runnable relayout) {
		Button button = Button.builder(Component.empty(), b -> {
			setOpen(!open);
			relayout.run();
		}).bounds(guiLeft + ViewerLayout.toggleX(imageWidth), top + ViewerLayout.TOGGLE_Y, ViewerLayout.TOGGLE_W, ViewerLayout.BUTTON_H).build();
		toggles.add(button);
		return button;
	}

	/** Updates the toggles' and panel buttons' labels and visibility; call every frame before drawing. */
	public void sync() {
		Component label = Component.translatable("screen.trimsgalore.station.view3d." + (open ? "on" : "off"));
		for (Button toggle : toggles) {
			toggle.setMessage(label);
		}
		resetButton.visible = open;
		walkButton.visible = open;
		closeButton.visible = overlays();
		for (int i = 0; i < 2; i++) {
			if (cornerButtons[i] == null) {
				continue;
			}
			cornerButtons[i].visible = open;
			cornerButtons[i].setIcon(cornerSpecs[i].icon().get());
			Component tip = cornerSpecs[i].tip().get();
			if (!tip.equals(cornerTips[i])) {
				cornerTips[i] = tip;
				cornerButtons[i].setTooltip(net.minecraft.client.gui.components.Tooltip.create(tip));
			}
		}
		walkButton.setMessage(Component.translatable("screen.trimsgalore.station.view3d." + (walking ? "walk.on" : "walk.off")));
	}

	/** True when the panel could not fit beside the GUI and lies over the screen (draw it after the GUI then). */
	public boolean overlays() {
		return open && ViewerLayout.overlays(panelX, guiLeft, imageWidth);
	}

	public boolean inPanel(double mx, double my) {
		return open && ViewerLayout.inPanel(mx, my, panelX, panelW, top, imageHeight);
	}

	// ---- input ------------------------------------------------------------------------------------------

	/** A click in the panel: the Reset and Walk buttons, or the start of a drag in the well. True = consumed. */
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!inPanel(event.x(), event.y())) {
			return false;
		}
		if (resetButton.mouseClicked(event, doubleClick) || walkButton.mouseClicked(event, doubleClick)
			|| closeButton.mouseClicked(event, doubleClick)) {
			return true;
		}
		for (IconButton corner : cornerButtons) {
			if (corner != null && corner.mouseClicked(event, doubleClick)) {
				return true;
			}
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && ViewerLayout.inView(event.x(), event.y(), panelX, panelW, top)) {
			dragging = true;
		}
		return true; // the panel may lie over the GUI: nothing under it gets the click
	}

	public boolean mouseDragged(double dx, double dy) {
		if (!dragging) {
			return false;
		}
		yaw += (float) dx * DRAG_SPEED;
		yaw = ((yaw % 360.0f) + 540.0f) % 360.0f - 180.0f;
		pitch = Math.clamp(pitch + (float) dy * DRAG_SPEED, -MAX_PITCH, MAX_PITCH);
		return true;
	}

	public boolean mouseReleased() {
		boolean was = dragging;
		dragging = false;
		return was;
	}

	/** The wheel over the well zooms. */
	public boolean mouseScrolled(double mx, double my, double notches) {
		if (!open || !ViewerLayout.inView(mx, my, panelX, panelW, top)) {
			return false;
		}
		zoom = Math.clamp(zoom * (float) Math.pow(WHEEL_STEP, notches), MIN_ZOOM, MAX_ZOOM);
		return true;
	}

	// ---- drawing ----------------------------------------------------------------------------------------

	/**
	 * Dresses the stand (helmet, chestplate, leggings, boots) when {@code key} changes; the pieces are built only then,
	 * so an unchanged look costs nothing per frame. Arms are shown (the sleeves swing with them).
	 */
	public void dress(Object key, Supplier<ItemStack[]> pieces) {
		Object level = Objects.requireNonNullElse(Minecraft.getInstance().level, "none");
		if (dressedKey == null || level != dressedLevel || !key.equals(dressedKey)) {
			stand.wearing(pieces.get());
			stand.showArms(true);
			dressedKey = key;
			dressedLevel = level;
		}
	}

	/**
	 * Draws the panel: vanilla panel look, the dark well with the stand framed on {@code piece} (null = the whole
	 * stand), the {@code overlay} (may be null) and the Reset and Walk buttons. Call {@link #sync} and {@link #dress}
	 * first.
	 */
	public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, EquipmentSlot piece, Overlay overlay) {
		int x = panelX;
		int y = top;
		g.fill(x, y, x + panelW, y + imageHeight, PANEL_LIGHT);
		g.fill(x + 1, y + 1, x + panelW, y + imageHeight, PANEL_DARK);
		g.fill(x + 1, y + 1, x + panelW - 1, y + imageHeight - 1, PANEL);
		int viewW = ViewerLayout.viewW(panelW);
		int vx = x + ViewerLayout.VIEW_X;
		int vy = y + ViewerLayout.VIEW_Y;
		g.fill(vx - 1, vy - 1, vx + viewW + 1, vy + ViewerLayout.VIEW_H + 1, PANEL_DARK);
		g.fill(vx, vy, vx + viewW + 1, vy + ViewerLayout.VIEW_H + 1, PANEL_LIGHT);
		g.fill(vx, vy, vx + viewW, vy + ViewerLayout.VIEW_H, WELL);
		drawStand(g, vx, vy, vx + viewW, vy + ViewerLayout.VIEW_H, piece, overlay, partialTick);
		for (IconButton corner : cornerButtons) {
			if (corner != null) {
				corner.extractRenderState(g, mouseX, mouseY, partialTick); // over the model
			}
		}
		resetButton.extractRenderState(g, mouseX, mouseY, partialTick);
		walkButton.extractRenderState(g, mouseX, mouseY, partialTick);
		if (closeButton.visible) {
			closeButton.extractRenderState(g, mouseX, mouseY, partialTick);
		}
	}

	private ArmorModelSet<ArmorStandArmorModel> models() {
		if (models == null) {
			models = ArmorModelSet.bake(ModelLayers.ARMOR_STAND_ARMOR, Minecraft.getInstance().getEntityModels(), ArmorStandArmorModel::new);
		}
		return models;
	}

	/** The view rotation in the GUI entity renderer's space: its y-down flip, then pitch, then yaw about entity up. */
	private static Quaternionf rotation(float yawDeg, float pitchDeg) {
		return new Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-pitchDeg)).rotateY((float) Math.toRadians(yawDeg));
	}

	/** Applies the living-entity transform for a stand facing the viewer (body rotation 180 = none). */
	public static void entityTransform(PoseStack pose) {
		pose.scale(-1.0f, -1.0f, 1.0f);
		pose.translate(0.0f, MODEL_Y, 0.0f);
	}

	private void drawStand(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, EquipmentSlot piece, Overlay overlay, float partialTick) {
		ArmorModelSet<ArmorStandArmorModel> set = models();
		if (!framed || framedPiece != piece || framedW != x1 - x0 || framedH != y1 - y0) {
			stand.limbs(0.0f, 0.0f); // frame the standing pose, whatever the walk's phase
			pose(set, stand.renderState());
			frame(set, piece, x1 - x0, y1 - y0);
			framed = true;
			framedPiece = piece;
			framedW = x1 - x0;
			framedH = y1 - y0;
		}
		if (walking) {
			Level level = Minecraft.getInstance().level;
			float t = WalkCycle.seconds(level == null ? 0L : level.getGameTime(), partialTick);
			stand.limbs(WalkCycle.leg(t), WalkCycle.arm(t));
		} else {
			stand.limbs(0.0f, 0.0f);
		}
		ArmorStandRenderState state = stand.renderState();
		pose(set, state); // an overlay uses these same per-part poses
		Quaternionf rotation = rotation(yaw, pitch);
		Vector3f translation = rotation.transform(new Vector3f(focus)).negate();
		float size = baseSize * zoom;
		PreviewStand.draw(g, state, size, translation, rotation, x0, y0, x1, y1);
		if (overlay != null) {
			overlay.draw(g, new View(state, set, x0, y0, x1, y1, size, translation, rotation));
		}
	}

	/** Poses the armor models exactly as the stand's render will: the renderer runs the same setupAnim on its state. */
	private static void pose(ArmorModelSet<ArmorStandArmorModel> set, ArmorStandRenderState state) {
		for (EquipmentSlot slot : PreviewStand.PIECES) {
			ArmorStandArmorModel model = set.get(slot);
			model.resetPose();
			model.setupAnim(state);
		}
	}

	/**
	 * Centers the view on the piece's model (null = all four pieces) and sizes it so that fills {@link #FILL} of the box
	 * at the default angles.
	 */
	private void frame(ArmorModelSet<ArmorStandArmorModel> set, EquipmentSlot piece, int w, int h) {
		PoseStack pose = new PoseStack();
		entityTransform(pose);
		Vector3f min = new Vector3f(Float.MAX_VALUE);
		Vector3f max = new Vector3f(-Float.MAX_VALUE);
		for (EquipmentSlot slot : piece == null ? PreviewStand.PIECES : new EquipmentSlot[] {piece}) {
			set.get(slot).root().getExtentsForGui(pose, p -> {
				min.min(p);
				max.max(p);
			});
		}
		if (min.x > max.x) {
			focus.set(0.0f, 1.0f, 0.0f);
			baseSize = h * FILL / 2.0f;
			return;
		}
		if (piece == EquipmentSlot.FEET) {
			max.y = min.y + (max.y - min.y) * BOOTS_SHARE;
		}
		focus.set(min).add(max).mul(0.5f);
		Quaternionf rotation = rotation(DEFAULT_YAW, DEFAULT_PITCH);
		float ex = 0.0f;
		float ey = 0.0f;
		for (int i = 0; i < 8; i++) {
			Vector3f c = new Vector3f((i & 1) == 0 ? min.x : max.x, (i & 2) == 0 ? min.y : max.y, (i & 4) == 0 ? min.z : max.z).sub(focus);
			rotation.transform(c);
			ex = Math.max(ex, Math.abs(c.x));
			ey = Math.max(ey, Math.abs(c.y));
		}
		baseSize = Math.min(w * FILL / (2.0f * Math.max(ex, 1.0e-3f)), h * FILL / (2.0f * Math.max(ey, 1.0e-3f)));
	}
}
