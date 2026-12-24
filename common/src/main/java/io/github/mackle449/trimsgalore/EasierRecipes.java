package io.github.mackle449.trimsgalore;

import io.github.mackle449.trimsgalore.platform.Registered;
import io.github.mackle449.trimsgalore.platform.Services;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/**
 * The per-world game rule {@code trimsgalore:easier_recipes} (default off): 1 of each material and the style additive
 * per tuner craft; one additive or gem per mortar bowl.
 */
public final class EasierRecipes {
	public static final Registered<GameRule<Boolean>> RULE = Services.REGISTRATION.register(Registries.GAME_RULE,
		TrimsGalore.id("easier_recipes"), () -> Services.CONTENT.booleanGameRule(GameRuleCategory.MISC, false));

	private EasierRecipes() {
	}
}
