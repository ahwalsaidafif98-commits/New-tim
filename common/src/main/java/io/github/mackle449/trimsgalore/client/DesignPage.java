package io.github.mackle449.trimsgalore.client;

import net.minecraft.network.chat.Component;

/**
 * The two pages of every design list (the station's Load popup, the tuner's pattern picker): the vanilla trim patterns,
 * and the player's saved journal designs. A button under the list switches to the other page; both screens label it
 * with {@link #switchLabel()} so the buttons read the same. The page is remembered per session ({@link GuiMemory}).
 */
public enum DesignPage {
	VANILLA("screen.trimsgalore.pages.vanilla"), JOURNAL("screen.trimsgalore.pages.journal");

	private final String key;

	DesignPage(String key) {
		this.key = key;
	}

	public DesignPage other() {
		return this == VANILLA ? JOURNAL : VANILLA;
	}

	/** The label of the button that leaves this page: the name of the page it goes to. */
	public Component switchLabel() {
		return Component.translatable(other().key);
	}

	/** The page's own name (list headers). */
	public Component title() {
		return Component.translatable(key);
	}
}
