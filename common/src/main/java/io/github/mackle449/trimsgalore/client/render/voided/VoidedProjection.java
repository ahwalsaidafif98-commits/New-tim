package io.github.mackle449.trimsgalore.client.render.voided;

/**
 * Where {@link VoidedProjected}'s color pass samples the offscreen star texture: the screen position vanilla's end
 * portal shader uses as its star coordinate ({@code projection_from_position} divided by w), computed per vertex, or the
 * anchored coordinate's place in its domain. Interpolating the screen position across a face is not exact, but
 * Voided's quads are one texel each, far too small for the error to show. Pure.
 */
final class VoidedProjection {
	/** Closest depth (blocks) a vertex projects from: one at or behind the camera would divide by zero or flip. */
	static final float NEAR = 0.05f;

	/**
	 * The armor anchor's star coordinate domain the offscreen pass renders ({@link VoidedStarTargets}): a square from
	 * {@code ANCHOR_MIN} spanning {@code ANCHOR_SPAN} on both axes. Worn pieces' part-local coordinates (blocks) and the
	 * item slab (0-1) land well inside; anything outside repeats.
	 */
	static final float ANCHOR_MIN = -2f, ANCHOR_SPAN = 4f;

	private VoidedProjection() {
	}

	/**
	 * Writes the anchored star texture's u, v (0-1 across {@link #ANCHOR_MIN}..+{@link #ANCHOR_SPAN}) of a point in the
	 * piece's own coordinates (blocks): the anchored shader's star coordinate {@code (x + z, y + (x - z) / 2)}.
	 */
	static void anchorUv(float x, float y, float z, float[] out) {
		out[0] = (x + z - ANCHOR_MIN) / ANCHOR_SPAN;
		out[1] = (y + 0.5f * (x - z) - ANCHOR_MIN) / ANCHOR_SPAN;
	}

	/**
	 * Writes u, v (0-1 across the window, v up) of the view space point ({@code x}, {@code y}, {@code z}; the camera looks
	 * down {@code -z}) for a camera with {@code tanHalfFov} = tan(vertical FOV / 2) and {@code aspect} = width / height.
	 */
	static void screenUv(float x, float y, float z, float tanHalfFov, float aspect, float[] out) {
		float depth = Math.max(-z, NEAR);
		out[0] = 0.5f + 0.5f * x / (depth * tanHalfFov * aspect);
		out[1] = 0.5f + 0.5f * y / (depth * tanHalfFov);
	}
}
