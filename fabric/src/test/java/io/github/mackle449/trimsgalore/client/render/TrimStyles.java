package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/** Style holders for tests (bootstraps the game's registries, which an ingredient needs). */
final class TrimStyles {
	static {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private TrimStyles() {
	}

	static Holder<TrimStyle> holder(StyleEffect effect, boolean special) {
		return Holder.direct(new TrimStyle(Ingredient.of(Items.GLOWSTONE_DUST), effect, Component.literal("test"), special));
	}
}
