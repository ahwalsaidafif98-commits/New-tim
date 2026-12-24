package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.mortar.MortarRules;
import java.util.Arrays;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;

/** The mortar's rules on a bowl of items (empties skipped, each stack counts as one item), ignoring knowledge. */
final class Grind {
	private Grind() {
	}

	static MortarRules.Result result(GameTestHelper helper, ItemStack... bowl) {
		return MortarRules.grind(Arrays.stream(bowl).filter(s -> !s.isEmpty())
			.map(s -> MortarRules.part(s, helper.getLevel().registryAccess())).toList());
	}

	/** The first product, or empty if the mortar refuses. */
	static ItemStack out(GameTestHelper helper, ItemStack... bowl) {
		return result(helper, bowl) instanceof MortarRules.Result.Ok ok ? ok.product().toStack() : ItemStack.EMPTY;
	}

	static boolean matches(GameTestHelper helper, ItemStack... bowl) {
		return !out(helper, bowl).isEmpty();
	}

	/** The refusal's translation key, or null if the mortar grinds. */
	static String refusal(GameTestHelper helper, ItemStack... bowl) {
		return result(helper, bowl) instanceof MortarRules.Result.Refused refused ? refused.key() : null;
	}
}
