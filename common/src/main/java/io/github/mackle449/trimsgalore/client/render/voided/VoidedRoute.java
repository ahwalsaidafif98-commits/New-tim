package io.github.mackle449.trimsgalore.client.render.voided;

import io.github.mackle449.trimsgalore.client.render.IrisCompat;

/**
 * How a Voided draw reaches the screen (pure). Iris replaces mod core shaders with the pack's programs only while it
 * draws the world, so without a pack, and in every GUI draw, Voided's own shader works; in the world under a pack the
 * mesh samples stars drawn offscreen by our shader instead ({@link VoidedProjected}).
 */
enum VoidedRoute {
	/** Our patched end portal shader ({@link VoidedPipeline}). */
	SHADER,
	/** Screen-projected UVs over stars our shader drew offscreen ({@link VoidedStarTargets}), through the pack's emissive entity program. */
	PROJECTED,
	/** Nothing: the pack's shadow map, where the armor under the trim already casts the shadow. */
	NONE;

	/**
	 * The route for a draw: {@code gui} = a GUI draw (orthographic or an item icon), {@code shadowPass} = Iris is drawing
	 * its shadow map (itself orthographic, so it is asked first).
	 */
	static VoidedRoute choose(IrisCompat.State iris, boolean gui, boolean shadowPass) {
		if (iris != IrisCompat.State.PACK) {
			return SHADER;
		}
		if (shadowPass) {
			return NONE;
		}
		return gui ? SHADER : PROJECTED;
	}
}
