package io.github.mackle449.trimsgalore.client;

import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.core.Rotations;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;

/**
 * The armor stand the GUI 3D previews draw (Dust Tuner, Trimming Station): a client-only entity, never added to the
 * level, dressed with preview pieces and drawn through vanilla's GUI entity renderer. One per screen.
 */
public final class PreviewStand {
	/** The preview stand's id: client-only, never in the level (negative ids are never assigned by the server). */
	public static final int ENTITY_ID = -0x7475;
	/** The armor slots, in the order {@link #wearing} takes its pieces. */
	public static final EquipmentSlot[] PIECES = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private ArmorStand stand;

	/** An armor piece wearing {@code trim} (sanitized), for a preview only. */
	public static ItemStack trimmed(Item item, TrimsGaloreTrim trim) {
		ItemStack stack = new ItemStack(item);
		stack.set(TrimsGaloreComponents.TRIM.get(), trim.sanitized());
		return stack;
	}

	/** The stand wearing {@code pieces} (helmet, chestplate, leggings, boots; an empty stack leaves the slot bare). */
	public ArmorStand wearing(ItemStack... pieces) {
		Minecraft minecraft = Minecraft.getInstance();
		if (stand == null || stand.level() != minecraft.level) {
			stand = new ArmorStand(minecraft.level, 0, 0, 0);
			stand.setId(ENTITY_ID); // never added to the level, but its renderer reads the id
		}
		for (int i = 0; i < PIECES.length; i++) {
			stand.setItemSlot(PIECES[i], i < pieces.length ? pieces[i] : ItemStack.EMPTY);
		}
		return stand;
	}

	/** Shows or hides the stand's own arms (vanilla stands hide them). Call {@link #wearing} first. */
	public void showArms(boolean show) {
		stand.setShowArms(show);
	}

	/**
	 * Poses the limbs: each default standing pose with degrees added to its x rotation, {@code legX} / {@code armX} on
	 * the right leg / arm and their negatives on the left (0, 0 = standing). The render state then carries these poses,
	 * so everything posed from it (the drawn stand, the hover outlines) moves together. Call {@link #wearing} first.
	 */
	public void limbs(float legX, float armX) {
		stand.setRightLegPose(swung(ArmorStand.DEFAULT_RIGHT_LEG_POSE, legX));
		stand.setLeftLegPose(swung(ArmorStand.DEFAULT_LEFT_LEG_POSE, -legX));
		stand.setRightArmPose(swung(ArmorStand.DEFAULT_RIGHT_ARM_POSE, armX));
		stand.setLeftArmPose(swung(ArmorStand.DEFAULT_LEFT_ARM_POSE, -armX));
	}

	private static Rotations swung(Rotations base, float x) {
		return new Rotations(base.x() + x, base.y(), base.z());
	}

	/**
	 * A fresh render state of the stand facing the viewer (body and head straight, no shadow or outline), for
	 * {@link #draw}. Call {@link #wearing} first.
	 */
	public ArmorStandRenderState renderState() {
		@SuppressWarnings("unchecked")
		EntityRenderer<? super ArmorStand, ?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(stand);
		ArmorStandRenderState state = (ArmorStandRenderState) renderer.createRenderState(stand, 1.0f);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		state.bodyRot = 180.0f;
		state.yRot = 0.0f;
		state.xRot = 0.0f;
		return state;
	}

	/**
	 * Draws {@code state} in the GUI box: {@code size} GUI pixels per block, posed as vanilla's GUI entity renderer
	 * does ({@code translation}, then {@code rotation}, both in its y-down space; see {@code GuiEntityRenderer}).
	 */
	public static void draw(GuiGraphicsExtractor g, ArmorStandRenderState state, float size, Vector3fc translation, Quaternionfc rotation,
		int x0, int y0, int x1, int y1) {
		g.entity(state, size, translation, rotation, null, x0, y0, x1, y1);
	}
}
