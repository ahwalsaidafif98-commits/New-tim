package io.github.mackle449.trimsgalore.gametest;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.ResolvedTrim;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimResolver;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimStyles;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/** Style registry, mortar styling (dust + additive) and mixing rules, smithing and tooltips. No rendering. */
public class StyleGameTests {

	private static ResourceKey<TrimStyle> key(String path) {
		return ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(path));
	}

	private static Holder<TrimStyle> style(GameTestHelper helper, String path) {
		return helper.getLevel().registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(key(path));
	}

	private static ItemStack dust(DustComposition composition, Holder<TrimStyle> style) {
		ItemStack stack = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		stack.set(TrimsGaloreComponents.DUST.get(), composition);
		if (style != null) {
			stack.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style));
		}
		return stack;
	}

	private static ItemStack goldDust(Holder<TrimStyle> style) {
		return dust(DustComposition.of(TrimMaterials.GOLD), style);
	}

	/** The mortar's bowl (no mortar item: the block is the mortar). */
	private static ItemStack[] mortarWith(ItemStack... inputs) {
		return inputs;
	}

	/** The styling bowl: dust + additive (no shard: styling is free of shards, user 2026-11-22). */
	private static ItemStack[] styleWith(ItemStack... inputs) {
		return inputs;
	}

	/** What the mortar grinds the bowl into (empty = refused). */
	private static ItemStack craft(GameTestHelper helper, ItemStack[] bowl) {
		return Grind.out(helper, bowl);
	}

	private static ItemStack styleCraft(GameTestHelper helper, ItemStack[] bowl) {
		return Grind.out(helper, bowl);
	}

	private static void assertStyle(GameTestHelper helper, ItemStack stack, String expected) {
		TrimStyleComponent style = stack.get(TrimsGaloreComponents.STYLE.get());
		if (expected == null) {
			helper.assertTrue(style == null, "expected no style, got " + style);
		} else {
			helper.assertTrue(style != null && style.style().isPresent() && style.style().get().is(key(expected)), "expected " + expected + ", got " + style);
		}
	}

	// ---- registry and data ----

	@GameTest
	public void starterStylesAreLoadedWithTheirAdditives(GameTestHelper helper) {
		String[][] expected = {
			{"pulsing", "blaze_powder"}, {"twinkling", "glowstone_dust"}, {"magmatic", "magma_cream"}, {"gateway", "nether_star"}, {"voided", "dragon_breath"}, {"echoing", "echo_shard"}, {"slime", "slime_ball"}};
		for (String[] e : expected) {
			TrimStyle style = style(helper, e[0]).value();
			helper.assertTrue(style.effect().kind().id().equals(TrimsGalore.id(switch (e[0]) {
				case "gateway" -> "animated_texture";
				case "voided" -> "end_portal";
				default -> e[0];
			})), e[0] + " has effect " + style.effect());
			Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(e[1]));
			helper.assertTrue(style.additive().test(new ItemStack(item)), e[0] + " does not accept " + e[1]);
			helper.assertTrue(!style.description().getString().isEmpty(), e[0] + " has no description");
		}
		helper.assertTrue(style(helper, "pulsing").value().effect().equals(new StyleEffect.Pulsing(40, 7.0f)), "pulsing defaults");
		helper.assertTrue(style(helper, "magmatic").value().effect().equals(
			new StyleEffect.Magmatic(StyleEffect.Magmatic.Source.FLOW, 1.0f)), "magmatic defaults (lava_flow, speed 1)");
		StyleEffect still = style(helper, "gametest_lava_still").value().effect();
		helper.assertTrue(still.equals(new StyleEffect.Magmatic(StyleEffect.Magmatic.Source.STILL, 2.0f)), "datapack lava_still params: " + still);
		helper.succeed();
	}

	@GameTest
	public void datapackStyleWorksAsAdditive(GameTestHelper helper) {
		// gametest_prismarine exists only in the gametest source set's data/, like a datapack would add it.
		ItemStack out = styleCraft(helper, styleWith(goldDust(null), new ItemStack(Items.PRISMARINE_SHARD)));
		helper.assertTrue(out.is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getCount() == 1, "crafted " + out);
		assertStyle(helper, out, "gametest_prismarine");
		helper.assertTrue(DustComposition.of(TrimMaterials.GOLD).equals(out.get(TrimsGaloreComponents.DUST.get())), "composition changed");
		helper.assertTrue(style(helper, "gametest_prismarine").value().effect().equals(new StyleEffect.Twinkling(6f, 12)), "effect params");
		helper.succeed();
	}

	@GameTest
	public void trimMaterialsNeverActAsAdditives(GameTestHelper helper) {
		// gametest_material_additive lists gold_ingot as an additive, but gold is a trim material, so it is a part.
		helper.assertTrue(TrimStyles.byAdditive(helper.getLevel().registryAccess(), new ItemStack(Items.GOLD_INGOT)).isEmpty(),
			"gold ingot was an additive");
		ItemStack out = craft(helper, mortarWith(new ItemStack(Items.GOLD_INGOT)));
		helper.assertTrue(out.getCount() == 1 && DustComposition.of(TrimMaterials.GOLD).equals(out.get(TrimsGaloreComponents.DUST.get())), "crafted " + out);
		assertStyle(helper, out, null);
		// Two golds are two parts, not a part plus an additive.
		ItemStack two = craft(helper, mortarWith(new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.GOLD_INGOT)));
		helper.assertTrue(two.getCount() == 2, "two golds crafted " + two);
		assertStyle(helper, two, null);
		// The material is not an additive for the styling recipe either.
		ItemStack mixed = styleCraft(helper, styleWith(goldDust(null), new ItemStack(Items.GOLD_INGOT)));
		helper.assertTrue(mixed.getCount() == 2, "dust + gold did not blend: " + mixed);
		assertStyle(helper, mixed, null);
		helper.succeed();
	}

	@GameTest
	public void itemMatchingTwoStylesUsesFirstById(GameTestHelper helper) {
		// zz_gametest_duplicate_blaze also takes blaze powder; "pulsing" sorts first.
		var found = TrimStyles.byAdditive(helper.getLevel().registryAccess(), new ItemStack(Items.BLAZE_POWDER));
		helper.assertTrue(found.isPresent() && found.get().is(key("pulsing")), "blaze powder resolved to " + found);
		helper.succeed();
	}

	// ---- mixing and styling rules ----

	@GameTest
	public void aRawMaterialStylesDirectly(GameTestHelper helper) {
		var level = helper.getLevel();
		for (Item additive : new Item[] {Items.BLAZE_POWDER, Items.MAGMA_CREAM, Items.NETHER_STAR}) {
			helper.assertTrue(Grind.out(helper, mortarWith(new ItemStack(Items.GOLD_INGOT), new ItemStack(additive))).getCount() == 1, additive + " + gold");
			helper.assertFalse(Grind.matches(helper, mortarWith(new ItemStack(additive))), additive + " alone matched");
			helper.assertTrue(Grind.out(helper, mortarWith(goldDust(null), new ItemStack(additive))).getCount() == 1, additive + " + dust blended"); // that is styling
		}
		assertStyle(helper, Grind.out(helper, mortarWith(new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.BLAZE_POWDER))), "pulsing");
		// Other non-parts still do not match.
		helper.assertFalse(Grind.matches(helper, mortarWith(new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.STICK))), "stick matched");
		helper.succeed();
	}

	@GameTest
	public void dustPlusAdditiveGivesOneStyledDustWithTheSameComposition(GameTestHelper helper) {
		DustComposition blend = DustComposition.blend(List.of(DustComposition.of(TrimMaterials.GOLD), DustComposition.of(TrimMaterials.DIAMOND)));
		ItemStack out = styleCraft(helper, styleWith(dust(blend, null), new ItemStack(Items.BLAZE_POWDER)));
		helper.assertTrue(out.is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getCount() == 1, "crafted " + out);
		helper.assertTrue(blend.equals(out.get(TrimsGaloreComponents.DUST.get())), "composition " + out.get(TrimsGaloreComponents.DUST.get()));
		assertStyle(helper, out, "pulsing");
		// Any order works.
		assertStyle(helper, styleCraft(helper, styleWith(new ItemStack(Items.SLIME_BALL), goldDust(null))), "slime");
		helper.succeed();
	}

	@GameTest
	public void restylingReplacesTheStyle(GameTestHelper helper) {
		ItemStack out = styleCraft(helper, styleWith(goldDust(style(helper, "pulsing")), new ItemStack(Items.GLOWSTONE_DUST)));
		helper.assertTrue(out.getCount() == 1 && DustComposition.of(TrimMaterials.GOLD).equals(out.get(TrimsGaloreComponents.DUST.get())), "crafted " + out);
		assertStyle(helper, out, "twinkling");
		helper.succeed();
	}

	@GameTest
	public void stylingNeedsExactlyMortarDustAndAdditive(GameTestHelper helper) {
		var level = helper.getLevel();
		ItemStack blaze = new ItemStack(Items.BLAZE_POWDER);
		helper.assertFalse(Grind.matches(helper, styleWith(blaze)), "additive alone matched");
		assertStyle(helper, Grind.out(helper, styleWith(goldDust(null))), null); // a lone dust is a 1-part blend: unchanged
		helper.assertFalse(Grind.matches(helper, styleWith(goldDust(null), blaze, new ItemStack(Items.GLOWSTONE_DUST))), "two additives matched");
		helper.assertFalse(Grind.matches(helper, styleWith(goldDust(null), blaze, new ItemStack(Items.STICK))), "extra item matched");
		helper.assertFalse(Grind.matches(helper, styleWith(goldDust(null), new ItemStack(Items.STICK))), "non-additive matched");
		helper.assertTrue(Grind.matches(helper, styleWith(new ItemStack(Items.GOLD_INGOT), blaze)), "raw material did not style");
		helper.assertFalse(Grind.matches(helper, styleWith(new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get()), blaze)), "empty dust matched");
		helper.assertTrue(Grind.out(helper, mortarWith(blaze)).isEmpty(), "assembled an invalid grid");
		// Styling costs no shard (user, 2026-11-22): a shard is not a mortar ingredient at all.
		helper.assertFalse(Grind.matches(helper, styleWith(goldDust(null), blaze, new ItemStack(TrimsGaloreItems.TRIM_SHARDS.get()))), "a shard matched");
		helper.assertTrue(Grind.matches(helper, styleWith(goldDust(null), blaze)), "mortar + dust + additive did not match");
		helper.succeed();
	}

	@GameTest
	public void mixingKeepsAStyleOnlyWhenEveryPartHasIt(GameTestHelper helper) {
		var level = helper.getLevel();
		Holder<TrimStyle> pulsing = style(helper, "pulsing");
		// 4 pulsing dusts -> 4 pulsing dusts (also of different compositions).
		ItemStack four = craft(helper, mortarWith(goldDust(pulsing), goldDust(pulsing),
			dust(DustComposition.of(TrimMaterials.IRON), pulsing), dust(DustComposition.of(TrimMaterials.COPPER), pulsing)));
		helper.assertTrue(four.getCount() == 4, "crafted " + four);
		assertStyle(helper, four, "pulsing");
		// Styled dust can't be recolored (user 2026-11-24): any unstyled or differently styled part refuses the blend.
		ItemStack[] eight = new ItemStack[8];
		java.util.Arrays.fill(eight, new ItemStack(Items.GOLD_INGOT));
		eight[0] = goldDust(pulsing);
		helper.assertFalse(Grind.matches(helper, mortarWith(eight)), "styled dust + materials matched");
		helper.assertFalse(Grind.matches(helper, mortarWith(goldDust(pulsing), new ItemStack(Items.DIAMOND))), "styled dust + diamond matched");
		helper.assertFalse(Grind.matches(helper, mortarWith(goldDust(pulsing), goldDust(null))), "styled + plain dust matched");
		helper.assertFalse(Grind.matches(helper, mortarWith(goldDust(pulsing), goldDust(style(helper, "twinkling")))), "two styles matched");
		// Special dust is not a part.
		ItemStack special = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		special.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style(helper, "magmatic")));
		helper.assertFalse(Grind.matches(helper, mortarWith(special, goldDust(null))), "special dust + dust matched");
		helper.assertFalse(Grind.matches(helper, mortarWith(special, new ItemStack(Items.GOLD_INGOT))), "special dust + gold matched");
		helper.succeed();
	}

	@GameTest
	public void stylingWithTheStyleItAlreadyHasDoesNotMatch(GameTestHelper helper) {
		var level = helper.getLevel();
		helper.assertFalse(Grind.matches(helper, styleWith(goldDust(style(helper, "pulsing")), new ItemStack(Items.BLAZE_POWDER))),
			"pulsing dust + blaze matched");
		helper.assertFalse(Grind.matches(helper, styleWith(special(helper, "magmatic"), new ItemStack(Items.MAGMA_CREAM))),
			"special magmatic + magma cream matched");
		helper.succeed();
	}

	private static ItemStack special(GameTestHelper helper, String path) {
		ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		dust.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style(helper, path)));
		return dust;
	}

	@GameTest
	public void eightPartsStillFit(GameTestHelper helper) {
		ItemStack[] gold = new ItemStack[8];
		java.util.Arrays.fill(gold, new ItemStack(Items.GOLD_INGOT));
		ItemStack eight = craft(helper, mortarWith(gold));
		helper.assertTrue(eight.getCount() == 8, "8 parts crafted " + eight);
		helper.succeed();
	}

	// ---- smithing ----

	private static Holder<TrimPattern> pattern(RegistryAccess access) {
		return access.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.BOLT);
	}

	private static SmithingMenu smithing(GameTestHelper helper, ServerPlayer player, ItemStack base, ItemStack addition) {
		SmithingMenu menu = new SmithingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		menu.getSlot(SmithingMenu.TEMPLATE_SLOT).set(new ItemStack(Items.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE));
		menu.getSlot(SmithingMenu.BASE_SLOT).set(base);
		menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).set(addition);
		menu.slotsChanged(menu.getSlot(SmithingMenu.BASE_SLOT).container);
		return menu;
	}

	private static ItemStack trimmedArmor(GameTestHelper helper, Optional<Holder<TrimStyle>> style) {
		ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
		armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern(helper.getLevel().registryAccess()),
			new PaletteSource.Blend(DustComposition.of(TrimMaterials.GOLD)), style));
		return armor;
	}

	@GameTest
	public void smithingCarriesTheStyle(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		Holder<TrimStyle> pulsing = style(helper, "pulsing");
		SmithingMenu menu = smithing(helper, player, new ItemStack(Items.DIAMOND_CHESTPLATE), goldDust(pulsing));
		ItemStack result = menu.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		TrimsGaloreTrim trim = result.get(TrimsGaloreComponents.TRIM.get());
		helper.assertTrue(trim != null, "no trimsgalore:trim on " + result);
		helper.assertTrue(trim.style().isPresent() && trim.style().get().is(key("pulsing")), "trim style " + trim.style());
		ResolvedTrim resolved = TrimResolver.resolve(result).orElseThrow();
		helper.assertTrue(resolved.style().equals(trim.style()), "resolver dropped the style");
		// An unstyled dust still gives no style.
		ItemStack plain = smithing(helper, player, new ItemStack(Items.DIAMOND_CHESTPLATE), goldDust(null))
			.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		helper.assertTrue(plain.get(TrimsGaloreComponents.TRIM.get()).style().isEmpty(), "unstyled dust gave a style");
		helper.succeed();
	}

	@GameTest
	public void identicalStyledTrimIsRejectedButAnyDifferenceIsNot(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		Holder<TrimStyle> pulsing = style(helper, "pulsing");
		ItemStack same = smithing(helper, player, trimmedArmor(helper, Optional.of(pulsing)), goldDust(pulsing))
			.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		helper.assertTrue(same.isEmpty(), "identical styled trim produced " + same);
		// Same pattern and colors, but a different style (or none, or a new one): allowed.
		ItemStack restyled = smithing(helper, player, trimmedArmor(helper, Optional.of(pulsing)), goldDust(style(helper, "twinkling")))
			.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		helper.assertTrue(!restyled.isEmpty() && restyled.get(TrimsGaloreComponents.TRIM.get()).style().get().is(key("twinkling")), "restyle gave " + restyled);
		ItemStack unstyled = smithing(helper, player, trimmedArmor(helper, Optional.of(pulsing)), goldDust(null))
			.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		helper.assertTrue(!unstyled.isEmpty() && unstyled.get(TrimsGaloreComponents.TRIM.get()).style().isEmpty(), "unstyling gave " + unstyled);
		ItemStack styledOnPlain = smithing(helper, player, trimmedArmor(helper, Optional.empty()), goldDust(pulsing))
			.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		helper.assertTrue(!styledOnPlain.isEmpty(), "styling an unstyled trim was rejected");
		helper.succeed();
	}

	// ---- save/load, sync, tooltips ----

	@GameTest
	public void styledDustSurvivesSaveLoadAndStacks(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		var ops = access.createSerializationContext(NbtOps.INSTANCE);
		ItemStack stack = goldDust(style(helper, "twinkling"));
		Tag saved = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
		ItemStack loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();
		assertStyle(helper, loaded, "twinkling");
		helper.assertTrue(ItemStack.isSameItemSameComponents(stack, loaded), "dust changed across save/load");
		// On disk the style is the plain registry id.
		helper.assertTrue(saved.toString().contains("trimsgalore:twinkling"), "saved form " + saved);
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
		ItemStack.STREAM_CODEC.encode(buf, stack);
		helper.assertTrue(ItemStack.isSameItemSameComponents(stack, ItemStack.STREAM_CODEC.decode(buf)), "dust changed over the wire");
		helper.succeed();
	}

	@GameTest
	public void styledTrimSurvivesSaveLoadAsAPlainId(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		var ops = access.createSerializationContext(NbtOps.INSTANCE);
		ItemStack armor = trimmedArmor(helper, Optional.of(style(helper, "magmatic")));
		Tag saved = ItemStack.CODEC.encodeStart(ops, armor).getOrThrow();
		ItemStack loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();
		TrimsGaloreTrim trim = loaded.get(TrimsGaloreComponents.TRIM.get());
		helper.assertTrue(trim != null && trim.style().isPresent() && trim.style().get().is(key("magmatic")), "loaded trim " + trim);
		helper.assertTrue(armor.get(TrimsGaloreComponents.TRIM.get()).equals(trim), "trim changed across save/load");
		helper.assertTrue(TrimResolver.resolve(loaded).orElseThrow().style().equals(trim.style()), "resolver lost the style");

		// The serialized style is a bare id string, so old saves (no style, or an id) decode as before.
		var jsonOps = access.createSerializationContext(JsonOps.INSTANCE);
		JsonElement json = TrimsGaloreTrim.CODEC.encodeStart(jsonOps, armor.get(TrimsGaloreComponents.TRIM.get())).getOrThrow();
		helper.assertTrue(json.getAsJsonObject().get("style").isJsonPrimitive()
			&& json.getAsJsonObject().get("style").getAsString().equals("trimsgalore:magmatic"), "json style " + json);
		JsonElement unstyled = TrimsGaloreTrim.CODEC.encodeStart(jsonOps, trimmedArmor(helper, Optional.empty()).get(TrimsGaloreComponents.TRIM.get())).getOrThrow();
		helper.assertTrue(!unstyled.getAsJsonObject().has("style"), "unstyled trim wrote a style: " + unstyled);
		helper.assertTrue(TrimsGaloreTrim.CODEC.parse(jsonOps, unstyled).getOrThrow().style().isEmpty(), "old-form trim gained a style");

		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
		TrimsGaloreTrim.STREAM_CODEC.encode(buf, armor.get(TrimsGaloreComponents.TRIM.get()));
		helper.assertTrue(armor.get(TrimsGaloreComponents.TRIM.get()).equals(TrimsGaloreTrim.STREAM_CODEC.decode(buf)), "trim changed over the wire");
		helper.succeed();
	}

	private static String tooltip(GameTestHelper helper, ItemStack stack) {
		List<Component> lines = stack.getTooltipLines(Item.TooltipContext.of(helper.getLevel()), null, TooltipFlag.NORMAL);
		return String.join("\n", lines.stream().map(Component::getString).toList());
	}

	@GameTest
	public void tooltipsShowTheStyle(GameTestHelper helper) {
		String dustText = tooltip(helper, goldDust(style(helper, "pulsing")));
		helper.assertTrue(dustText.contains("Style: Pulsing"), "dust tooltip:\n" + dustText);
		String plainDust = tooltip(helper, goldDust(null));
		helper.assertFalse(plainDust.contains("Style:"), "unstyled dust tooltip:\n" + plainDust);
		String armorText = tooltip(helper, trimmedArmor(helper, Optional.of(style(helper, "twinkling"))));
		helper.assertTrue(armorText.contains("Style: Twinkling"), "armor tooltip:\n" + armorText);
		String plainArmor = tooltip(helper, trimmedArmor(helper, Optional.empty()));
		helper.assertFalse(plainArmor.contains("Style:"), "unstyled armor tooltip:\n" + plainArmor);
		helper.succeed();
	}

	// ---- glow (an add-on for any trim: a flag on dust and trim, not a style) ----

	/** Glow in the mortar: the bowl's contents. */
	private static ItemStack glowCraft(GameTestHelper helper, ItemStack... inputs) {
		return Grind.out(helper, inputs);
	}
	private static boolean glows(ItemStack stack) {
		TrimStyleComponent style = stack.get(TrimsGaloreComponents.STYLE.get());
		return style != null && style.glow();
	}

	@GameTest
	public void glowInkSacMakesAnyDustGlowAndKeepsItsStyle(GameTestHelper helper) {
		ItemStack sac = new ItemStack(Items.GLOW_INK_SAC);
		Holder<TrimStyle> pulsing = style(helper, "pulsing");
		// Plain dust: composition kept, glow on, no style.
		ItemStack plain = glowCraft(helper, goldDust(null), sac);
		helper.assertTrue(plain.is(TrimsGaloreItems.TRIMMING_DUST.get()) && plain.getCount() == 1 && glows(plain)
			&& DustComposition.of(TrimMaterials.GOLD).equals(plain.get(TrimsGaloreComponents.DUST.get()))
			&& plain.get(TrimsGaloreComponents.STYLE.get()).style().isEmpty(), "plain glow " + plain);
		// Styled dust: style kept.
		ItemStack styled = glowCraft(helper, sac, ItemStack.EMPTY, goldDust(pulsing));
		helper.assertTrue(glows(styled) && styled.get(TrimsGaloreComponents.STYLE.get()).style().get().is(key("pulsing")), "styled glow " + styled);
		// Special (tuned preset) dust: stays special, style and glow both set.
		ItemStack special = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		special.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style(helper, "magmatic")));
		ItemStack lit = glowCraft(helper, special, sac);
		helper.assertTrue(glows(lit) && lit.get(TrimsGaloreComponents.DUST.get()) == null
			&& lit.get(TrimsGaloreComponents.STYLE.get()).style().get().is(key("magmatic")), "special glow " + lit);
		helper.succeed();
	}

	@GameTest
	public void glowRecipeRejectsGlowingDustAndAnythingElse(GameTestHelper helper) {
		ItemStack sac = new ItemStack(Items.GLOW_INK_SAC);
		ItemStack glowDust = glowCraft(helper, goldDust(null), sac);
		helper.assertTrue(glowCraft(helper, glowDust, sac).isEmpty(), "already glowing dust matched");
		helper.assertFalse(glows(glowCraft(helper, goldDust(null))), "dust alone started glowing");
		helper.assertTrue(glowCraft(helper, sac).isEmpty(), "sac alone matched");
		helper.assertTrue(glowCraft(helper, goldDust(null), sac, new ItemStack(Items.STICK)).isEmpty(), "extra item matched");
		helper.assertTrue(glowCraft(helper, goldDust(null), sac, new ItemStack(Items.GLOW_INK_SAC), new ItemStack(Items.STICK)).isEmpty(), "extra item with two sacs matched");
		helper.assertTrue(glowCraft(helper, new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get()), sac).isEmpty(), "empty dust matched");
		helper.assertTrue(glowCraft(helper, goldDust(null), new ItemStack(Items.INK_SAC)).isEmpty(), "ink sac matched");
		// Glow ink sac is no longer a style additive.
		helper.assertTrue(TrimStyles.byAdditive(helper.getLevel().registryAccess(), sac).isEmpty(), "glow ink sac is still an additive");
		helper.succeed();
	}

	@GameTest
	public void glowCarriesFromDustToTrimAndSurvivesStylingAndTheGem(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		Holder<TrimStyle> pulsing = style(helper, "pulsing");
		ItemStack sac = new ItemStack(Items.GLOW_INK_SAC);
		// Dust -> armor: the trim has the style and the glow.
		ItemStack glowDust = glowCraft(helper, goldDust(pulsing), sac);
		ItemStack armor = smithing(helper, player, trimmedArmor(helper, Optional.empty()), glowDust).getSlot(SmithingMenu.RESULT_SLOT).getItem();
		TrimsGaloreTrim trim = armor.get(TrimsGaloreComponents.TRIM.get());
		helper.assertTrue(trim != null && trim.glow() && trim.style().get().is(key("pulsing")), "armor " + armor);
		helper.assertTrue(TrimResolver.resolve(armor).get().glow(), "resolver lost glow");
		// Glow without a style also carries; plain dust gives glow false.
		ItemStack glowOnly = smithing(helper, player, trimmedArmor(helper, Optional.empty()), glowCraft(helper, goldDust(null), sac))
			.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		helper.assertTrue(glowOnly.get(TrimsGaloreComponents.TRIM.get()).glow() && glowOnly.get(TrimsGaloreComponents.TRIM.get()).style().isEmpty(), "glow-only armor " + glowOnly);
		ItemStack dim = smithing(helper, player, trimmedArmor(helper, Optional.empty()), goldDust(pulsing)).getSlot(SmithingMenu.RESULT_SLOT).getItem();
		helper.assertTrue(!dim.get(TrimsGaloreComponents.TRIM.get()).glow(), "plain dust gave glow");
		// Same style and colors, only glow differs: the trim is a change, not rejected as identical.
		ItemStack upgraded = smithing(helper, player, dim, glowDust).getSlot(SmithingMenu.RESULT_SLOT).getItem();
		helper.assertTrue(!upgraded.isEmpty() && upgraded.get(TrimsGaloreComponents.TRIM.get()).glow(), "glow upgrade gave " + upgraded);
		// Restyling glowing dust keeps its glow; the stylish gem keeps it too.
		ItemStack restyled = styleCraft(helper, styleWith(glowDust, new ItemStack(Items.SLIME_BALL)));
		helper.assertTrue(glows(restyled) && restyled.get(TrimsGaloreComponents.STYLE.get()).style().get().is(key("slime")), "restyle " + restyled);
		ItemStack magmatic = glowCraft(helper, goldDust(style(helper, "magmatic")), sac);
		ItemStack gemmed = Grind.out(helper, mortarWith(new ItemStack(TrimsGaloreItems.STYLISH_GEM.get()), magmatic));
		helper.assertTrue(glows(gemmed) && gemmed.get(TrimsGaloreComponents.DUST.get()) == null, "gem lost glow: " + gemmed);
		// Mixing keeps glow only if every part glows.
		helper.assertTrue(glows(craft(helper, mortarWith(glowDust, glowCraft(helper, goldDust(pulsing), sac)))), "all-glow blend lost glow");
		helper.assertFalse(glows(craft(helper, mortarWith(glowDust, goldDust(pulsing)))), "mixed blend kept glow");
		helper.succeed();
	}

	@GameTest
	public void glowShowsInTooltipsAndOldGlowingDataMigrates(GameTestHelper helper) {
		ItemStack sac = new ItemStack(Items.GLOW_INK_SAC);
		ItemStack glowDust = glowCraft(helper, goldDust(null), sac);
		helper.assertTrue(tooltip(helper, glowDust).contains("Glow"), "dust tooltip:\n" + tooltip(helper, glowDust));
		helper.assertFalse(tooltip(helper, goldDust(null)).contains("Glow"), "plain dust tooltip shows Glow");
		ItemStack armor = trimmedArmor(helper, Optional.empty());
		TrimsGaloreTrim t = armor.get(TrimsGaloreComponents.TRIM.get());
		armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(t.pattern(), t.palette(), t.style(), true, t.styleParams()));
		helper.assertTrue(tooltip(helper, armor).contains("Glow"), "armor tooltip:\n" + tooltip(helper, armor));
		// Old data naming the removed style reads as glow with no style (dust and trim; the unit test covers the codec alone).
		RegistryOps<Tag> ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		TrimStyleComponent oldDust = TrimStyleComponent.CODEC.parse(ops, net.minecraft.nbt.StringTag.valueOf("trimsgalore:glowing")).getOrThrow();
		helper.assertTrue(oldDust.glow() && oldDust.style().isEmpty(), "old dust " + oldDust);
		Tag trimTag = TrimsGaloreTrim.CODEC.encodeStart(ops, t).getOrThrow();
		((net.minecraft.nbt.CompoundTag) trimTag).putString("style", "trimsgalore:glowing");
		TrimsGaloreTrim oldTrim = TrimsGaloreTrim.CODEC.parse(ops, trimTag).getOrThrow();
		helper.assertTrue(oldTrim.glow() && oldTrim.style().isEmpty(), "old trim " + oldTrim);
		// A trim written before the glow field existed (no "glow") reads as false.
		helper.assertFalse(TrimsGaloreTrim.CODEC.parse(ops, TrimsGaloreTrim.CODEC.encodeStart(ops, t).getOrThrow()).getOrThrow().glow(), "missing glow read as true");
		helper.succeed();
	}
}
