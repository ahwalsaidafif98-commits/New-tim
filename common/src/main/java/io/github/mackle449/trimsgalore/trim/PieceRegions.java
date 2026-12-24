package io.github.mackle449.trimsgalore.trim;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * Which cells of a design belong to which armor piece: the UV rectangles each piece's model parts occupy on the
 * 64x32 humanoid armor sheets. Derived from the vanilla humanoid armor model's cube UV layout (never from textures):
 * a box at texture offset (u, v) of size w x h x d unwraps to six faces: top (u+d, v, w, d), bottom (u+d+w, v, w, d),
 * right (u, v+d, d, h), front (u+d, v+d, w, h), left (u+d+w, v+d, d, h), back (u+2d+w, v+d, w, h). The left arm and
 * leg are mirrored copies of the right ones and share their UVs.
 * <ul>
 * <li>head box (offset 0,0; 8x8x8), layer 1: helmet
 * <li>body box (16,16; 8x12x4) and arm box (40,16; 4x12x4): chestplate on layer 1; the body again on layer 2 for leggings
 * <li>leg box (0,16; 4x12x4): boots on layer 1, leggings on layer 2
 * </ul>
 * Pure; no Minecraft state.
 */
public final class PieceRegions {
	/** A rectangle of a layer's 64x32 sheet; {@code layer} is 1 (outer armor sheet) or 2 (leggings sheet). */
	public record Region(int layer, int x, int y, int w, int h) {
	}

	/** One model cube: texture offset (u, v) and size w x h x d, on design layer 1 or 2. */
	public record Box(int layer, int u, int v, int w, int h, int d) {
		/** The six faces' rectangles: top, bottom, right, front, left, back. */
		public List<Region> faces() {
			return PieceRegions.faces(layer, u, v, w, h, d);
		}
	}

	private static final List<Box> HEAD_BOXES = List.of(new Box(1, 0, 0, 8, 8, 8));
	private static final List<Box> CHEST_BOXES = List.of(new Box(1, 16, 16, 8, 12, 4), new Box(1, 40, 16, 4, 12, 4));
	private static final List<Box> LEGS_BOXES = List.of(new Box(2, 16, 16, 8, 12, 4), new Box(2, 0, 16, 4, 12, 4));
	private static final List<Box> FEET_BOXES = List.of(new Box(1, 0, 16, 4, 12, 4));

	private static final List<Region> HEAD = facesOf(HEAD_BOXES);
	private static final List<Region> CHEST = facesOf(CHEST_BOXES);
	private static final List<Region> LEGS = facesOf(LEGS_BOXES);
	private static final List<Region> FEET = facesOf(FEET_BOXES);

	private PieceRegions() {
	}

	/** The six faces of one box at texture offset (u, v). */
	private static List<Region> faces(int layer, int u, int v, int w, int h, int d) {
		return List.of(
			new Region(layer, u + d, v, w, d),
			new Region(layer, u + d + w, v, w, d),
			new Region(layer, u, v + d, d, h),
			new Region(layer, u + d, v + d, w, h),
			new Region(layer, u + d + w, v + d, d, h),
			new Region(layer, u + 2 * d + w, v + d, w, h));
	}

	private static List<Region> facesOf(List<Box> boxes) {
		List<Region> out = new ArrayList<>();
		for (Box box : boxes) {
			out.addAll(box.faces());
		}
		return List.copyOf(out);
	}

	/** The model cubes of an armor slot (all on one layer); empty for any other slot. */
	public static List<Box> boxes(EquipmentSlot slot) {
		return switch (slot) {
			case HEAD -> HEAD_BOXES;
			case CHEST -> CHEST_BOXES;
			case LEGS -> LEGS_BOXES;
			case FEET -> FEET_BOXES;
			default -> List.of();
		};
	}

	/** True for the four armor slots a design has parts for. */
	public static boolean isArmorSlot(EquipmentSlot slot) {
		return slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
	}

	/** The regions of an armor slot (HEAD, CHEST, LEGS, FEET); empty for any other slot. */
	public static List<Region> regions(EquipmentSlot slot) {
		return switch (slot) {
			case HEAD -> HEAD;
			case CHEST -> CHEST;
			case LEGS -> LEGS;
			case FEET -> FEET;
			default -> List.of();
		};
	}

	/** Every piece's regions together (what a design can use at all). */
	public static List<Region> all() {
		List<Region> out = new ArrayList<>();
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			out.addAll(regions(slot));
		}
		return List.copyOf(out);
	}
}
