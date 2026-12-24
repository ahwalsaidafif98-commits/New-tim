package io.github.mackle449.trimsgalore.platform;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Client-side events. */
public interface ClientEventHooks {
	/** Draws over a screen after it extracts its own render state. */
	@FunctionalInterface
	interface ScreenExtract {
		void extract(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta);
	}

	/** The client has finished starting. */
	void onClientStarted(Consumer<Minecraft> listener);

	/** End of every client tick. */
	void onClientTickEnd(Consumer<Minecraft> listener);

	/** The client joined a world or server. */
	void onJoin(Consumer<Minecraft> listener);

	/** The client left a world or server. */
	void onDisconnect(Consumer<Minecraft> listener);

	/** A player attacks an entity. Fires on both logical sides; never cancels the attack. */
	void onAttackEntity(BiConsumer<Player, Entity> listener);

	/** A screen finished initializing (opened or resized). */
	void onScreenAfterInit(Consumer<Screen> listener);

	/** Runs {@code callback} after {@code screen} extracts, each time it does. */
	void afterScreenExtract(Screen screen, ScreenExtract callback);

	/** After the level's render state is extracted, before the level renders. */
	void onLevelExtractionEnd(Runnable listener);
}
