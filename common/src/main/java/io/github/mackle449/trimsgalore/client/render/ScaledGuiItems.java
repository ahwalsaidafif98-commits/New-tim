package io.github.mackle449.trimsgalore.client.render;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Enlarged GUI item icons drawn at their drawn size. Vanilla rasterizes every GUI item once into its item atlas at
 * slot size (16 GUI px) and blits that raster through the pose, so a scaled pose magnifies its pixels: fine for 16 px
 * textures, but Voided's stars (drawn at framebuffer resolution) come out as blown-up blocks. These icons go into one
 * picture-in-picture texture per screen frame instead (Fabric's {@code PictureInPictureRendererRegistry}), rendered at
 * the icon's real size. Item layers built for it know so ({@link #extracting}): Voided then keeps the slot icons' star
 * grain. Render thread only.
 */
public final class ScaledGuiItems {
	private static boolean extracting;

	private ScaledGuiItems() {
	}

	/** One icon: {@code stack} drawn {@code scale} x 16 GUI px square with its top left at ({@code x}, {@code y}). */
	public record Icon(ItemStack stack, int x, int y, int scale) {
	}

	/** A built icon. */
	public record Entry(TrackingItemStackRenderState item, int x, int y, int scale) {
	}

	/** The icons of one draw call and their union bounds (GUI px, absolute). */
	public record State(List<Entry> entries, int x0, int y0, int x1, int y1, @Nullable ScreenRectangle scissorArea,
		@Nullable ScreenRectangle bounds) implements PictureInPictureRenderState {
		@Override
		public float scale() {
			return 1f;
		}
	}

	/** True while an item state for these icons is being built (item layers appended now draw in this renderer). */
	public static boolean extracting() {
		return extracting;
	}

	/**
	 * Draws {@code icons} (absolute GUI coordinates; the current pose is ignored, as for vanilla's entity previews). At
	 * most one call per screen frame: vanilla keeps one picture-in-picture renderer per state class.
	 */
	public static void draw(GuiGraphicsExtractor g, List<Icon> icons) {
		Minecraft mc = Minecraft.getInstance();
		List<Entry> entries = new ArrayList<>();
		int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE;
		for (Icon icon : icons) {
			if (icon.stack().isEmpty()) {
				continue;
			}
			TrackingItemStackRenderState item = new TrackingItemStackRenderState();
			extracting = true;
			try {
				mc.getItemModelResolver().updateForTopItem(item, icon.stack(), ItemDisplayContext.GUI, mc.level, mc.player, 0);
			} finally {
				extracting = false;
			}
			entries.add(new Entry(item, icon.x(), icon.y(), icon.scale()));
			x0 = Math.min(x0, icon.x());
			y0 = Math.min(y0, icon.y());
			x1 = Math.max(x1, icon.x() + 16 * icon.scale());
			y1 = Math.max(y1, icon.y() + 16 * icon.scale());
		}
		if (!entries.isEmpty()) {
			g.guiRenderState.addPicturesInPictureState(new State(List.copyOf(entries), x0, y0, x1, y1, null,
				PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null)));
		}
	}

	/** Renders a {@link State}: each icon at its offset from the region's center, scaled like vanilla's atlas slots. */
	public static final class Renderer extends PictureInPictureRenderer<State> {
		@Override
		public Class<State> getRenderStateClass() {
			return State.class;
		}

		@Override
		protected void renderToTexture(State state, PoseStack poseStack, SubmitNodeCollector collector) {
			boolean flat = state.entries().stream().noneMatch(e -> e.item().usesBlockLight());
			Minecraft.getInstance().gameRenderer.lighting().setupFor(flat ? Lighting.Entry.ITEMS_FLAT : Lighting.Entry.ITEMS_3D);
			float cx = (state.x0() + state.x1()) / 2f;
			float cy = (state.y0() + state.y1()) / 2f;
			for (Entry e : state.entries()) {
				poseStack.pushPose();
				poseStack.translate(e.x() + 8f * e.scale() - cx, e.y() + 8f * e.scale() - cy, 0f);
				// Base pose is (gs, gs, -gs) in GUI px; this makes it vanilla's atlas slot transform (s, -s, s).
				float s = 16f * e.scale();
				poseStack.scale(s, -s, -s);
				e.item().submit(poseStack, collector, 15728880, OverlayTexture.NO_OVERLAY, 0);
				poseStack.popPose();
			}
		}

		@Override
		protected float getTranslateY(int height, int guiScale) {
			return height / 2f;
		}

		@Override
		protected String getTextureLabel() {
			return "trimsgalore_scaled_items";
		}
	}
}
