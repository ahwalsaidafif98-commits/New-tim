package io.github.mackle449.trimsgalore.client.render.overlay;

/**
 * A palette-independent overlay for animated trim styles: per-pixel intensity masks, one per time step, drawn over
 * the trim as a second, full-bright pass tinted with the trim palette's lightest color. Implementations are pure
 * (no GL, no Minecraft classes), so they are unit-testable. There is no loop: a frame key is a step number that
 * grows without bound, and the texture cache keeps only a few recent steps.
 */
public interface OverlayMask {
	/** The step to show at a client time in ticks (game time plus partial tick); steps only grow with time. */
	long frameAt(double timeTicks);

	/**
	 * Fills {@code outAlpha} (length width * height, row-major) with this step's overlay intensity in [0, 255].
	 * {@code trimAlpha} is the base trim texture's alpha per pixel: pixels with trimAlpha 0 are not trim and must get 0.
	 */
	void fill(long frame, int width, int height, int[] trimAlpha, int[] outAlpha);

	/** True if the frame carries its own colors ({@link #fillColors}) and is drawn untinted; else white, tinted at draw. */
	default boolean colored() {
		return false;
	}

	/** Fills {@code outRgb} (width * height, 0xRRGGBB) with this step's colors; only called when {@link #colored}. */
	default void fillColors(long frame, int width, int height, int[] outRgb) {
	}

	/** True if the overlay draws full-bright (standard); false = it takes world light. */
	default boolean fullBright() {
		return true;
	}

	/** True if {@link #fillColors(long, int, int, int[], int[])} needs the trim texture's own shade index per texel. */
	default boolean needsShadeIndices() {
		return false;
	}

	/** As {@link #fillColors(long, int, int, int[])} given each texel's own palette shade index (0-7, row-major). */
	default void fillColors(long frame, int width, int height, int[] shadeIndex, int[] outRgb) {
		fillColors(frame, width, height, outRgb);
	}
}
