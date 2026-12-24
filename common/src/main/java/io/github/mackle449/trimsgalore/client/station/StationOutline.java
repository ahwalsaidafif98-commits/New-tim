package io.github.mackle449.trimsgalore.client.station;

import io.github.mackle449.trimsgalore.client.PreviewStand;
import io.github.mackle449.trimsgalore.client.PreviewViewer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;
import org.joml.Vector3f;

/**
 * The station's one extra over the shared 3D viewer: the texel under the net's hover cell outlined on every face that
 * shows it (an {@link PreviewViewer.Overlay}).
 *
 * <p>The outline is computed from the same armor models, posed by the same render state, as the drawn stand, so it
 * lands on the drawn texels.
 */
final class StationOutline {
	/** The hover outline: the net's hover-cell color, thickness in GUI pixels. */
	private static final int OUTLINE = 0xFFFFFFFF;
	private static final float OUTLINE_WIDTH = 1.0f;

	private StationOutline() {
	}

	/**
	 * The hover outline: the texel's corners on each face of the worn pieces' models that samples it (design layer 1 =
	 * helmet, chestplate, boots; layer 2 = leggings), projected as the stand is drawn; faces turned away are skipped.
	 * {@code cell} = {layer, x, y}.
	 */
	static void draw(GuiGraphicsExtractor g, PreviewViewer.View view, int[] cell) {
		g.enableScissor(view.x0(), view.y0(), view.x1(), view.y1());
		for (EquipmentSlot slot : PreviewStand.PIECES) {
			boolean leggings = slot == EquipmentSlot.LEGS;
			if (leggings != (cell[0] == 2) || worn(view.state(), slot).isEmpty()) {
				continue;
			}
			for (TexelFaces.Hit hit : TexelFaces.find(view.models().get(slot).root(), view.modelPose(), 64, 32, cell[1], cell[2])) {
				if (hit.normal().z() <= 0.0f) {
					continue; // facing away from the viewer
				}
				Vector3f[] c = hit.corners();
				for (int i = 0; i < 4; i++) {
					line(g, c[i].x, c[i].y, c[(i + 1) % 4].x, c[(i + 1) % 4].y);
				}
			}
		}
		g.disableScissor();
	}

	private static ItemStack worn(ArmorStandRenderState state, EquipmentSlot slot) {
		return switch (slot) {
			case HEAD -> state.headEquipment;
			case CHEST -> state.chestEquipment;
			case LEGS -> state.legsEquipment;
			default -> state.feetEquipment;
		};
	}

	/** A line {@link #OUTLINE_WIDTH} thick from (ax, ay) to (bx, by), extended at both ends so corners close. */
	private static void line(GuiGraphicsExtractor g, float ax, float ay, float bx, float by) {
		float len = (float) Math.hypot(bx - ax, by - ay);
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(ax, ay);
		pose.rotate((float) Math.atan2(by - ay, bx - ax));
		pose.translate(-OUTLINE_WIDTH / 2.0f, -OUTLINE_WIDTH / 2.0f);
		pose.scale(len + OUTLINE_WIDTH, OUTLINE_WIDTH);
		g.fill(0, 0, 1, 1, OUTLINE);
		pose.popMatrix();
	}
}
