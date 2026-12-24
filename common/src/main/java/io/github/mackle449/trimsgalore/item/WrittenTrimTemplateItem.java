package io.github.mackle449.trimsgalore.item;

import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * The written template. A named design is its item name, like a written book's title, read from the design itself so
 * it holds for every route that makes one (station, copy, command, creative) with no component to keep in sync. It is
 * not {@code CUSTOM_NAME}: an anvil rename still wins on top, and the title is not italic.
 */
public class WrittenTrimTemplateItem extends Item {
	public WrittenTrimTemplateItem(Properties properties) {
		super(properties);
	}

	@Override
	public Component getName(ItemStack stack) {
		TrimDesign design = stack.get(TrimsGaloreComponents.DESIGN.get());
		if (design != null && design.name().isPresent()) {
			return Component.literal(design.name().get());
		}
		return super.getName(stack);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> consumer, TooltipFlag flag) {
		TrimDesign design = stack.get(TrimsGaloreComponents.DESIGN.get());
		if (design != null && design.name().isPresent()) {
			consumer.accept(Component.translatable(getDescriptionId()).withStyle(ChatFormatting.GRAY));
		}
		super.appendHoverText(stack, context, display, consumer, flag);
	}
}
