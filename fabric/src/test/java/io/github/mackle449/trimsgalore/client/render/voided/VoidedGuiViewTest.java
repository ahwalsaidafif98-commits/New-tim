package io.github.mackle449.trimsgalore.client.render.voided;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class VoidedGuiViewTest {
	private static final float FOV = 70f;
	private static final float ASPECT = 16f / 9f;

	/** Vanilla's screen star coordinate (projection_from_position, divided by w) for a view-space point. */
	private static float[] worldUv(float x, float y, float z) {
		Matrix4f proj = new Matrix4f().setPerspective((float) Math.toRadians(FOV), ASPECT, 0.05f, 100f);
		Vector4f clip = proj.transform(new Vector4f(x, y, z, 1f));
		return new float[] {0.5f * (clip.x / clip.w + 1), 0.5f * (clip.y / clip.w + 1)};
	}

	private static float[] guiUv(float px, float py, float pxPerBlock) {
		float[] out = new float[2];
		VoidedGuiView.screenUv(px, py, pxPerBlock, FOV, ASPECT, out);
		return out;
	}

	@Test
	void previewStarsMatchAWorldCameraAtTheViewDistance() {
		float d = -VoidedGuiView.VIEW_DISTANCE;
		float[] w0 = worldUv(0, 0, d);
		float[] w1 = worldUv(0.4f, 0.7f, d);
		// 0.4 blocks right and 0.7 up: GUI pixels grow downward.
		float s = 120f;
		float[] g0 = guiUv(10, 20, s);
		float[] g1 = guiUv(10 + 0.4f * s, 20 - 0.7f * s, s);
		assertEquals(w1[0] - w0[0], g1[0] - g0[0], 1e-5);
		assertEquals(w1[1] - w0[1], g1[1] - g0[1], 1e-5);
	}

	@Test
	void starsKeepTheirSizeOnThePieceAtAnyPreviewScale() {
		float[] a = guiUv(0.25f * 90, 0.5f * 90, 90);
		float[] b = guiUv(0.25f * 240, 0.5f * 240, 240);
		assertEquals(a[0], b[0], 1e-6);
		assertEquals(a[1], b[1], 1e-6);
	}

	@Test
	void liftIsTheWorldLayeringOffsetAtTheViewDistance() {
		// Perspective layering at bias 2 scales view space by 1 - 2/4096: at 3 blocks that is 3 * 2/4096 blocks.
		assertEquals(3f * 2f / 4096f * 135f, VoidedGuiView.lift(135f), 1e-6);
		// Far above the orthographic layering's 2/512 px that z-fought.
		assertEquals(true, VoidedGuiView.lift(90f) > 10 * 2f / 512f);
	}

	@Test
	void enlargedIconStarsKeepTheSlotGrain() {
		// A slot icon's star coordinate moves 1/512 per framebuffer pixel across vanilla's 512 px item atlas (y down = v
		// down); an enlarged icon's moves the same per pixel of its own texture, whatever its scale.
		float[] a = new float[2];
		float[] b = new float[2];
		VoidedGuiView.itemUv(40, 60, a);
		VoidedGuiView.itemUv(40 + 64, 60 + 32, b);
		assertEquals(64f / 512f, b[0] - a[0], 1e-6);
		assertEquals(-32f / 512f, b[1] - a[1], 1e-6);
	}
}
