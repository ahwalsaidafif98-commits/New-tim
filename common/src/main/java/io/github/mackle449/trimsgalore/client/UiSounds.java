package io.github.mackle449.trimsgalore.client;

import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Vanilla UI sounds for the mod's custom-drawn widgets (vanilla widgets play their own). */
public final class UiSounds {
	/** One drag tick per two game ticks at most. */
	static final long TICK_INTERVAL_MS = 100;
	private static long lastTick = -TICK_INTERVAL_MS;

	private UiSounds() {
	}

	public static void click() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	/** A quiet hat tick for dragging a picker; y01 is the pointer height in its widget (0 top .. 1 bottom). */
	public static void tick(float y01) {
		long now = Util.getMillis();
		if (!tickDue(now, lastTick)) {
			return;
		}
		lastTick = now;
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), tickPitch(y01), 0.25F));
	}

	/** Top of a widget is the high note (1.6), bottom the low one (0.8). */
	static float tickPitch(double y01) {
		return (float) (0.8 + 0.8 * (1 - Math.clamp(y01, 0, 1)));
	}

	static boolean tickDue(long now, long last) {
		return now - last >= TICK_INTERVAL_MS;
	}
}
