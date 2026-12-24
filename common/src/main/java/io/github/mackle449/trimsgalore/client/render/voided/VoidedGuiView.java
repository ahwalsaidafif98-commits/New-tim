package io.github.mackle449.trimsgalore.client.render.voided;

/**
 * Worn Voided in a GUI entity preview (the Dust Tuner's armor stand, the inventory player): vanilla draws those into a
 * small picture-in-picture texture with an orthographic projection in framebuffer pixels. Two world assumptions break
 * there, and this is the math that replaces them. Pure.
 *
 * <ul>
 *   <li>Screen-anchored stars: vanilla's shader takes the star coordinate from the screen position, normalized over the
 *   render target. In the world that is the window; in a preview it is the preview's own texture, so the pattern shrank
 *   to the preview box (smaller, slower stars). In a preview the mesh instead carries the coordinate vanilla's shader
 *   would compute for a perspective camera {@link #VIEW_DISTANCE} blocks away at the player's FOV and window aspect
 *   ({@link #screenUv}), through the armor-anchor attribute: same star size and drift relative to the piece.</li>
 *   <li>Depth: the orthographic layering offset is {@code bias / 512} framebuffer pixels, about 1/100 of what the world's
 *   perspective layering gives at a normal distance, so the coplanar texel mesh z-fought with the armor on faces turned
 *   away from the viewer. {@link #lift} is the world offset at {@link #VIEW_DISTANCE}, in preview pixels.</li>
 * </ul>
 *
 * <p>GUI item icons draw into vanilla's item atlas (at least {@link #ITEM_ATLAS_PX} square, larger when a screen shows
 * many items) or, enlarged ({@code ScaledGuiItems}), into their own picture-in-picture texture at real size. Vanilla's
 * screen coordinate spans that whole texture, so the star grain followed its size (blocky stars in a 1024 px atlas);
 * every GUI icon's stars instead use the grain of the minimum atlas ({@link #itemUv}).
 */
public final class VoidedGuiView {
	/** Blocks between the virtual camera and the piece: a player looking at someone's armor. */
	public static final float VIEW_DISTANCE = 3f;
	/** Voided's worn layering strength ({@code VoidedPipeline.WORN_LAYERING}); perspective scales view space by bias / 4096. */
	static final float LAYERING_BIAS = 2f;

	private VoidedGuiView() {
	}

	/**
	 * The star coordinate for a preview vertex at framebuffer pixel ({@code px}, {@code py}) (y down, as the GUI's
	 * orthographic projection has it): vanilla's screen coordinate ({@code projection_from_position}, divided by w) for a
	 * camera {@link #VIEW_DISTANCE} blocks away, up to a constant offset, which the pattern can't show. {@code pxPerBlock}
	 * is the preview's scale; {@code aspect} the window's width over height. Writes u, v into {@code out}.
	 */
	public static void screenUv(float px, float py, float pxPerBlock, float fovDegrees, float aspect, float[] out) {
		float halfHeight = VIEW_DISTANCE * (float) Math.tan(Math.toRadians(fovDegrees) / 2);
		out[0] = 0.5f * px / pxPerBlock / (halfHeight * aspect);
		out[1] = -0.5f * py / pxPerBlock / halfHeight;
	}

	/**
	 * Vanilla's GUI item atlas at its usual (and minimum) size: slot icons take their screen-anchored star coordinate over
	 * this many framebuffer pixels.
	 */
	public static final float ITEM_ATLAS_PX = 512f;

	/**
	 * The star coordinate for a GUI icon's vertex at pixel ({@code px}, {@code py}) (y down) of the texture it draws into
	 * (the item atlas or an enlarged icon's picture-in-picture texture): the coordinate over {@link #ITEM_ATLAS_PX}, so
	 * stars keep the slot grain at any atlas size and icon scale, up to a constant offset. Writes u, v into {@code out}.
	 */
	public static void itemUv(float px, float py, float[] out) {
		out[0] = px / ITEM_ATLAS_PX;
		out[1] = -py / ITEM_ATLAS_PX;
	}

	/** Preview pixels to move the mesh toward the viewer: the world's layering offset at {@link #VIEW_DISTANCE}. */
	public static float lift(float pxPerBlock) {
		return LAYERING_BIAS * VIEW_DISTANCE / 4096f * pxPerBlock;
	}
}
