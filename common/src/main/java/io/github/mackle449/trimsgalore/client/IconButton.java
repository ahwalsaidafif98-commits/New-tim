package io.github.mackle449.trimsgalore.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** A small square button holding only an item icon (its name is the tooltip), for the preview pickers. */
public final class IconButton extends Button {
	private ItemStack icon = ItemStack.EMPTY;

	public IconButton(int x, int y, int size, OnPress onPress) {
		super(x, y, size, size, Component.empty(), onPress, DEFAULT_NARRATION);
	}

	public void setIcon(ItemStack icon) {
		this.icon = icon;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		extractDefaultSprite(g);
		g.item(icon, getX() + (getWidth() - 16) / 2, getY() + (getHeight() - 16) / 2);
	}
}
