package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import java.nio.ByteBuffer;

/**
 * Reads mip 0 of a GPU texture back to ARGB pixels, mirroring {@code net.minecraft.client.Screenshot
 * .takeScreenshot}: a map-readable buffer, {@code copyTextureToBuffer}, then map and read in the completion
 * callback. The callback fires on a later frame, so {@link #start} returns a {@link Pending} that the test
 * thread polls (via {@code ClientGameTestContext.waitFor}). {@link #start} is render-thread only.
 */
final class GpuReadback {
	private GpuReadback() {
	}

	static final class Pending {
		private volatile PixelImage result;
		private volatile RuntimeException failure;

		boolean isDone() {
			return result != null || failure != null;
		}

		PixelImage get() {
			if (failure != null) {
				throw failure;
			}
			if (result == null) {
				throw new IllegalStateException("readback not finished");
			}
			return result;
		}
	}

	static Pending start(GpuTexture texture) {
		if (texture.getFormat() != GpuFormat.RGBA8_UNORM) {
			throw new IllegalStateException("Unsupported readback format " + texture.getFormat() + " for " + texture.getLabel());
		}
		int width = texture.getWidth(0);
		int height = texture.getHeight(0);
		int blockSize = texture.getFormat().blockSize();
		GpuDevice device = RenderSystem.getDevice();
		Pending pending = new Pending();
		GpuBuffer buffer = device.createBuffer(() -> "trimsgalore readback",
			GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) width * height * blockSize);
		try {
			device.createCommandEncoder().copyTextureToBuffer(texture, buffer, 0L, () -> {
				try (buffer; GpuBufferSlice.MappedView view = buffer.map(true, false)) {
					ByteBuffer data = view.data();
					int[] argb = new int[width * height];
					for (int i = 0; i < argb.length; i++) {
						argb[i] = PixelImage.abgrToArgb(data.getInt(i * blockSize));
					}
					pending.result = new PixelImage(width, height, argb);
				} catch (RuntimeException e) {
					pending.failure = e;
				}
			}, 0);
		} catch (RuntimeException e) {
			buffer.close(); // the completion callback will never run
			throw e;
		}
		return pending;
	}
}
