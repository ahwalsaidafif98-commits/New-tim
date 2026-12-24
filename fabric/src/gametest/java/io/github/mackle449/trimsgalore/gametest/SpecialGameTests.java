package io.github.mackle449.trimsgalore.gametest;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.recipe.DustTrimRecipe;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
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
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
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
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/** Special dust: stylish gem and styling in the mortar, blending, smithing (palette None), save/load, wire id 3 and tooltips. */
public class SpecialGameTests {

	private static Holder<TrimStyle> style(GameTestHelper helper, String path) {
		return helper.getLevel().registryAccess().lookupOrThrow(TrimStyle.KEY)
			.getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(path)));
	}

	/** The mortar's bowl (the block is the mortar). */
	private static ItemStack[] mortarWith(ItemStack... inputs) {
		return inputs;
	}

	/** The styling bowl (colored dust styling costs no shard, user 2026-11-22). */
	private static ItemStack[] styleWith(ItemStack... inputs) {
		return inputs;
	}

	/** Inputs + the stylish gem special dust pays for restyling. */
	private static ItemStack[] gemStyleWith(ItemStack... inputs) {
		ItemStack[] all = new ItemStack[inputs.length + 1];
		System.arraycopy(inputs, 0, all, 0, inputs.length);
		all[inputs.length] = new ItemStack(TrimsGaloreItems.STYLISH_GEM.get());
		return all;
	}

	private static ItemStack craft(GameTestHelper helper, ItemStack[] bowl) {
		return Grind.out(helper, bowl);
	}

	private static ItemStack special(GameTestHelper helper, String style) {
		ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		dust.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style(helper, style)));
		return dust;
	}

	private static ItemStack colored(GameTestHelper helper, String style) {
		ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		dust.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(TrimMaterials.GOLD));
		if (style != null) {
			dust.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style(helper, style)));
		}
		return dust;
	}

	private static ItemStack styleCraft(GameTestHelper helper, ItemStack[] bowl) {
		return Grind.out(helper, bowl);
	}

	/** The stylish gem in the mortar: the bowl's contents. */
	private static ItemStack gemCraft(GameTestHelper helper, ItemStack... inputs) {
		return Grind.out(helper, inputs);
	}

	private static CraftingInput grid(ItemStack... stacks) {
		List<ItemStack> items = new ArrayList<>(List.of(stacks));
		while (items.size() < 9) {
			items.add(ItemStack.EMPTY);
		}
		return CraftingInput.of(3, 3, items);
	}

	private static Holder<TrimPattern> pattern(RegistryAccess access) {
		return access.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.BOLT);
	}

	private static String tooltip(GameTestHelper helper, ItemStack stack) {
		List<Component> lines = stack.getTooltipLines(Item.TooltipContext.of(helper.getLevel()), null, TooltipFlag.NORMAL);
		return String.join("\n", lines.stream().map(Component::getString).toList());
	}

	@GameTest
	public void gemAndMagmaticDustMakeSpecialMagmaticDustAndIsConsumed(GameTestHelper helper) {
		ItemStack gem = new ItemStack(TrimsGaloreItems.STYLISH_GEM.get());
		ItemStack out = gemCraft(helper, gem, colored(helper, "magmatic"));
		helper.assertTrue(out.is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getCount() == 1, "crafted " + out);
		helper.assertTrue(out.get(TrimsGaloreComponents.DUST.get()) == null, "special dust has a composition");
		TrimStyleComponent style = out.get(TrimsGaloreComponents.STYLE.get());
		helper.assertTrue(style != null && style.style().get().is(TrimsGalore.id("magmatic")), "style " + style);
		// Gateway works the same, in any order.
		ItemStack gateway = gemCraft(helper, colored(helper, "gateway"), gem);
		helper.assertTrue(gateway.get(TrimsGaloreComponents.DUST.get()) == null && gateway.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("gateway")),
			"gateway " + gateway);
		helper.succeed();
	}

	@GameTest
	public void gemNeedsExactlyOneStyledDustThatSupportsSpecial(GameTestHelper helper) {
		ItemStack gem = new ItemStack(TrimsGaloreItems.STYLISH_GEM.get());
		helper.assertTrue(gemCraft(helper, gem, colored(helper, null)).isEmpty(), "gem + plain dust matched");
		ItemStack glowOnly = colored(helper, null);
		glowOnly.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(java.util.Optional.empty(), true));
		helper.assertTrue(gemCraft(helper, gem, glowOnly).isEmpty(), "gem + glow-only dust matched");
		helper.assertTrue(gemCraft(helper, gem, special(helper, "magmatic")).isEmpty(), "gem + special dust matched");
		helper.assertTrue(gemCraft(helper, gem, colored(helper, "magmatic"), colored(helper, "magmatic")).isEmpty(), "gem + two dusts matched");
		helper.assertTrue(gemCraft(helper, gem, colored(helper, "magmatic"), new ItemStack(Items.STICK)).isEmpty(), "extra item matched");
		helper.assertTrue(gemCraft(helper, colored(helper, "magmatic")).get(TrimsGaloreComponents.DUST.get()) != null, "dust without gem went special");
		helper.assertTrue(gemCraft(helper, new ItemStack(Items.WATER_BUCKET), colored(helper, "magmatic")).isEmpty(), "water gem matched");
		helper.assertTrue(gemCraft(helper, gem).isEmpty(), "gem alone matched");
		helper.succeed();
	}

	@GameTest
	public void milkNoLongerMakesSpecialDust(GameTestHelper helper) {
		helper.assertTrue(gemCraft(helper, new ItemStack(Items.MILK_BUCKET), colored(helper, "magmatic")).isEmpty(), "milk + dust matched");
		helper.assertTrue(helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING,
			grid(new ItemStack(Items.MILK_BUCKET), colored(helper, "magmatic")), helper.getLevel()).isEmpty(), "milk + dust crafted something");
		helper.succeed();
	}

	@GameTest
	public void stylishGemRecipeIsTwoDiamondsAndTwoShardsPlus(GameTestHelper helper) {
		ItemStack shards = new ItemStack(TrimsGaloreItems.TRIM_SHARDS.get());
		ItemStack diamond = new ItemStack(Items.DIAMOND);
		ItemStack e = ItemStack.EMPTY;
		CraftingInput good = grid(e, diamond, e, shards, e, shards, e, diamond, e);
		var holder = helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, good, helper.getLevel()).orElse(null);
		helper.assertTrue(holder != null, "gem recipe did not match");
		ItemStack out = holder.value().assemble(good);
		helper.assertTrue(out.is(TrimsGaloreItems.STYLISH_GEM.get()) && out.getCount() == 1, "crafted " + out);
		// The old diagonal and a swapped plus (shards top/bottom) do not craft.
		CraftingInput diagonal = CraftingInput.of(2, 2, List.of(diamond, shards, shards, diamond));
		helper.assertTrue(helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, diagonal, helper.getLevel()).isEmpty(), "old diagonal matched");
		CraftingInput swapped = grid(e, shards, e, diamond, e, diamond, e, shards, e);
		helper.assertTrue(helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, swapped, helper.getLevel()).isEmpty(), "swapped plus matched");
		helper.succeed();
	}

	@GameTest
	public void additiveAloneNoLongerMakesSpecialDust(GameTestHelper helper) {
		for (Item additive : new Item[] {Items.MAGMA_CREAM, Items.NETHER_STAR, Items.BLAZE_POWDER}) {
			helper.assertTrue(craft(helper, mortarWith(new ItemStack(additive))).isEmpty(), additive + " alone matched mixing");
			helper.assertTrue(!Grind.matches(helper, styleWith(new ItemStack(additive))), additive + " alone matched styling");
		}
		helper.succeed();
	}

	@GameTest
	public void stylingSpecialDustKeepsItSpecialAndNeedsAnSpecialStyle(GameTestHelper helper) {
		// Special dust pays a stylish gem, not a shard.
		helper.assertTrue(styleCraft(helper, styleWith(special(helper, "magmatic"), new ItemStack(Items.NETHER_STAR))).isEmpty(),
			"special + additive + shard matched");
		helper.assertTrue(styleCraft(helper, mortarWith(special(helper, "magmatic"), new ItemStack(Items.NETHER_STAR))).isEmpty(),
			"special + additive with nothing extra matched");
		ItemStack gemmed = styleCraft(helper, gemStyleWith(colored(helper, null), new ItemStack(Items.MAGMA_CREAM)));
		helper.assertTrue(gemmed.getCount() == 1 && gemmed.get(TrimsGaloreComponents.DUST.get()) == null
			&& gemmed.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("magmatic")), "additive + gem " + gemmed);
		ItemStack out = styleCraft(helper, gemStyleWith(special(helper, "magmatic"), new ItemStack(Items.NETHER_STAR)));
		helper.assertTrue(out.getCount() == 1 && out.get(TrimsGaloreComponents.DUST.get()) == null
			&& out.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("gateway")), "restyled special dust " + out);
		// A glow ink sac is no style additive: it cannot style special dust.
		helper.assertTrue(styleCraft(helper, gemStyleWith(special(helper, "magmatic"), new ItemStack(Items.GLOW_INK_SAC))).isEmpty(),
			"special + glow ink sac matched");
		// A composition-less dust with no style at all is not dust.
		helper.assertTrue(styleCraft(helper, styleWith(new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get()), new ItemStack(Items.MAGMA_CREAM))).isEmpty(),
			"empty dust matched");
		// Colored dust takes the special-capable styles as usual (and keeps its composition).
		ItemStack gold = styleCraft(helper, styleWith(colored(helper, null), new ItemStack(Items.MAGMA_CREAM)));
		helper.assertTrue(DustComposition.of(TrimMaterials.GOLD).equals(gold.get(TrimsGaloreComponents.DUST.get()))
			&& gold.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("magmatic")), "gold magmatic " + gold);
		helper.succeed();
	}

	@GameTest
	public void specialDustIsNotAMixingPart(GameTestHelper helper) {
		helper.assertTrue(craft(helper, mortarWith(new ItemStack(Items.GOLD_INGOT), special(helper, "magmatic"))).isEmpty(), "gold + special matched");
		helper.assertTrue(craft(helper, mortarWith(colored(helper, null), special(helper, "magmatic"))).isEmpty(), "dust + special matched");
		helper.assertTrue(craft(helper, mortarWith(special(helper, "magmatic"))).isEmpty(), "special dust alone matched");
		helper.assertTrue(craft(helper, mortarWith(special(helper, "magmatic"), special(helper, "magmatic"))).isEmpty(), "two special dusts matched");
		helper.succeed();
	}

	@GameTest
	public void smithingGivesPaletteNoneAndMagmatic(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		SmithingMenu menu = new SmithingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		menu.getSlot(SmithingMenu.TEMPLATE_SLOT).set(new ItemStack(Items.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE));
		ItemStack base = new ItemStack(Items.DIAMOND_CHESTPLATE);
		menu.getSlot(SmithingMenu.BASE_SLOT).set(base);
		menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).set(special(helper, "magmatic"));
		menu.slotsChanged(menu.getSlot(SmithingMenu.BASE_SLOT).container);
		ItemStack result = menu.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		TrimsGaloreTrim trim = result.get(TrimsGaloreComponents.TRIM.get());
		helper.assertTrue(trim != null, "no trimsgalore:trim on " + result);
		helper.assertTrue(trim.palette() instanceof PaletteSource.None, "palette " + trim.palette());
		helper.assertTrue(trim.style().isPresent() && trim.style().get().is(TrimsGalore.id("magmatic")), "style " + trim.style());
		helper.assertTrue(result.get(DataComponents.TRIM) == null, "vanilla trim kept");
		// Dust with neither composition nor a special style gives nothing.
		ItemStack empty = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		helper.assertTrue(DustTrimRecipe.applyDust(base, empty, pattern(helper.getLevel().registryAccess())).isEmpty(), "empty dust trimmed");
		helper.succeed();
	}

	@GameTest
	public void specialDustAndTrimSurviveSaveLoadAndSync(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		var ops = access.createSerializationContext(NbtOps.INSTANCE);
		ItemStack dust = special(helper, "magmatic");
		Tag saved = ItemStack.CODEC.encodeStart(ops, dust).getOrThrow();
		ItemStack loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();
		helper.assertTrue(ItemStack.isSameItemSameComponents(dust, loaded) && loaded.get(TrimsGaloreComponents.DUST.get()) == null, "dust changed");

		ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
		armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern(access), new PaletteSource.None(), Optional.of(style(helper, "magmatic"))));
		Tag savedArmor = ItemStack.CODEC.encodeStart(ops, armor).getOrThrow();
		helper.assertTrue(ItemStack.isSameItemSameComponents(armor, ItemStack.CODEC.parse(ops, savedArmor).getOrThrow()), "trim changed across save/load");
		JsonElement json = TrimsGaloreTrim.CODEC.encodeStart(access.createSerializationContext(JsonOps.INSTANCE),
			armor.get(TrimsGaloreComponents.TRIM.get())).getOrThrow();
		helper.assertTrue(json.getAsJsonObject().get("palette").getAsJsonObject().get("type").getAsString().equals("none"), "json " + json);

		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
		ItemStack.STREAM_CODEC.encode(buf, armor);
		helper.assertTrue(ItemStack.isSameItemSameComponents(armor, ItemStack.STREAM_CODEC.decode(buf)), "trim changed over the wire");
		helper.succeed();
	}

	@GameTest
	public void paletteNoneHasWireIdThree(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
		PaletteSource.STREAM_CODEC.encode(buf, new PaletteSource.None());
		helper.assertTrue(buf.readableBytes() == 1 && buf.getByte(buf.readerIndex()) == 3,
			"None wire form is " + buf.readableBytes() + " bytes, first " + buf.getByte(buf.readerIndex()));
		helper.assertTrue(PaletteSource.STREAM_CODEC.decode(buf) instanceof PaletteSource.None, "None did not round trip");
		// The existing ids are unchanged.
		RegistryFriendlyByteBuf ref = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
		PaletteSource.STREAM_CODEC.encode(ref, new PaletteSource.Ref(Identifier.parse("minecraft:trim/gold")));
		helper.assertTrue(ref.getByte(ref.readerIndex()) == 0, "Ref id changed");
		RegistryFriendlyByteBuf blend = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
		PaletteSource.STREAM_CODEC.encode(blend, new PaletteSource.Blend(DustComposition.of(TrimMaterials.GOLD)));
		helper.assertTrue(blend.getByte(blend.readerIndex()) == 2, "Blend id changed");
		helper.succeed();
	}

	@GameTest
	public void tooltipsSaySpecialAndMagma(GameTestHelper helper) {
		String dustText = tooltip(helper, special(helper, "magmatic"));
		helper.assertTrue(dustText.contains("Special") && dustText.contains("Style: Magmatic"), "dust tooltip:\n" + dustText);
		helper.assertTrue(!tooltip(helper, new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get())).contains("Special"), "plain dust says Special");
		ItemStack colored = special(helper, "magmatic");
		colored.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(TrimMaterials.GOLD));
		helper.assertTrue(!tooltip(helper, colored).contains("Special"), "gold magmatic dust says Special");
		ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
		armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern(helper.getLevel().registryAccess()), new PaletteSource.None(),
			Optional.of(style(helper, "magmatic"))));
		String armorText = tooltip(helper, armor);
		helper.assertTrue(armorText.contains("Material: Magma") && armorText.contains("Style: Magmatic"), "armor tooltip:\n" + armorText);
		helper.assertTrue(!armorText.contains("%"), "armor tooltip lists a composition:\n" + armorText);
		helper.succeed();
	}

	@GameTest
	public void netherStarStylesGatewayDustAndSmithingCopiesIt(GameTestHelper helper) {
		// Nether star styles gold dust through the styling recipe; a stylish gem then washes it to special gateway dust.
		ItemStack gold = styleCraft(helper, styleWith(colored(helper, null), new ItemStack(Items.NETHER_STAR)));
		helper.assertTrue(craft(helper, mortarWith(new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.NETHER_STAR))).get(TrimsGaloreComponents.STYLE.get()) != null, "raw gold not styled");
		ItemStack out = gemCraft(helper, new ItemStack(TrimsGaloreItems.STYLISH_GEM.get()), gold);
		helper.assertTrue(out.is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getCount() == 1, "crafted " + out);
		helper.assertTrue(out.get(TrimsGaloreComponents.DUST.get()) == null, "special gateway dust has a composition");
		helper.assertTrue(out.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("gateway")), "style " + out.get(TrimsGaloreComponents.STYLE.get()));
		helper.assertTrue(gold.getCount() == 1 && DustComposition.of(TrimMaterials.GOLD).equals(gold.get(TrimsGaloreComponents.DUST.get()))
			&& gold.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("gateway")), "gold gateway " + gold);
		// Effect is data: animated_texture on the portal, light 11.
		StyleEffect effect = style(helper, "gateway").value().effect();
		helper.assertTrue(effect.equals(new StyleEffect.AnimatedTexture(Identifier.withDefaultNamespace("block/nether_portal"), 1f, 11, 1, 6, true)), "effect " + effect);
		helper.assertTrue(style(helper, "gateway").value().special(), "gateway is not special");

		// Smithing copies the style: special dust gives palette None + gateway; colored dust keeps its palette.
		ServerPlayer player = Knows.player(helper);
		for (ItemStack dust : new ItemStack[] {out, gold}) {
			SmithingMenu menu = new SmithingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
			menu.getSlot(SmithingMenu.TEMPLATE_SLOT).set(new ItemStack(Items.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE));
			menu.getSlot(SmithingMenu.BASE_SLOT).set(new ItemStack(Items.DIAMOND_CHESTPLATE));
			menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).set(dust);
			menu.slotsChanged(menu.getSlot(SmithingMenu.BASE_SLOT).container);
			TrimsGaloreTrim trim = menu.getSlot(SmithingMenu.RESULT_SLOT).getItem().get(TrimsGaloreComponents.TRIM.get());
			helper.assertTrue(trim != null && trim.style().isPresent() && trim.style().get().is(TrimsGalore.id("gateway")), "smithing style " + trim);
			helper.assertTrue(dust == out ? trim.palette() instanceof PaletteSource.None : trim.palette() instanceof PaletteSource.Blend, "palette " + trim.palette());
		}
		// Tooltips: dust says Special, armor says Material: Portal.
		String dustText = tooltip(helper, out);
		helper.assertTrue(dustText.contains("Special") && dustText.contains("Style: Gateway"), "dust tooltip:\n" + dustText);
		ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
		armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern(helper.getLevel().registryAccess()), new PaletteSource.None(),
			Optional.of(style(helper, "gateway"))));
		String armorText = tooltip(helper, armor);
		helper.assertTrue(armorText.contains("Material: Portal") && armorText.contains("Style: Gateway"), "armor tooltip:\n" + armorText);
		helper.succeed();
	}

	@GameTest
	public void dragonBreathStylesVoidedDustAndSmithingCopiesIt(GameTestHelper helper) {
		// Dragon's breath styles gold dust through the styling recipe; a stylish gem then washes it to special voided dust.
		ItemStack gold = styleCraft(helper, styleWith(colored(helper, null), new ItemStack(Items.DRAGON_BREATH)));
		helper.assertTrue(craft(helper, mortarWith(new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.DRAGON_BREATH))).get(TrimsGaloreComponents.STYLE.get()) != null, "raw gold not styled");
		ItemStack out = gemCraft(helper, new ItemStack(TrimsGaloreItems.STYLISH_GEM.get()), gold);
		helper.assertTrue(out.is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getCount() == 1, "crafted " + out);
		helper.assertTrue(out.get(TrimsGaloreComponents.DUST.get()) == null, "special voided dust has a composition");
		helper.assertTrue(out.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("voided")), "style " + out.get(TrimsGaloreComponents.STYLE.get()));
		helper.assertTrue(gold.getCount() == 1 && DustComposition.of(TrimMaterials.GOLD).equals(gold.get(TrimsGaloreComponents.DUST.get()))
			&& gold.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("voided")), "gold voided " + gold);
		// Effect is data: end_portal at brightness 1.25.
		StyleEffect effect = style(helper, "voided").value().effect();
		helper.assertTrue(effect.equals(new StyleEffect.EndPortal(2f)), "effect " + effect);
		helper.assertTrue(style(helper, "voided").value().special(), "voided is not special");

		// Smithing copies the style: special dust gives palette None + voided; colored dust keeps its palette.
		ServerPlayer player = Knows.player(helper);
		for (ItemStack dust : new ItemStack[] {out, gold}) {
			SmithingMenu menu = new SmithingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
			menu.getSlot(SmithingMenu.TEMPLATE_SLOT).set(new ItemStack(Items.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE));
			menu.getSlot(SmithingMenu.BASE_SLOT).set(new ItemStack(Items.DIAMOND_CHESTPLATE));
			menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).set(dust);
			menu.slotsChanged(menu.getSlot(SmithingMenu.BASE_SLOT).container);
			TrimsGaloreTrim trim = menu.getSlot(SmithingMenu.RESULT_SLOT).getItem().get(TrimsGaloreComponents.TRIM.get());
			helper.assertTrue(trim != null && trim.style().isPresent() && trim.style().get().is(TrimsGalore.id("voided")), "smithing style " + trim);
			helper.assertTrue(dust == out ? trim.palette() instanceof PaletteSource.None : trim.palette() instanceof PaletteSource.Blend, "palette " + trim.palette());
		}
		// Tooltips: dust says Special, armor says Material: Void.
		String dustText = tooltip(helper, out);
		helper.assertTrue(dustText.contains("Special") && dustText.contains("Style: Voided"), "dust tooltip:\n" + dustText);
		ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
		armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern(helper.getLevel().registryAccess()), new PaletteSource.None(),
			Optional.of(style(helper, "voided"))));
		String armorText = tooltip(helper, armor);
		helper.assertTrue(armorText.contains("Material: Void") && armorText.contains("Style: Voided"), "armor tooltip:\n" + armorText);
		helper.succeed();
	}

	@GameTest
	public void echoShardStylesEchoingDustAndSmithingCopiesIt(GameTestHelper helper) {
		// Echo shard styles gold dust through the styling recipe; a stylish gem then washes it to special echoing dust.
		ItemStack gold = styleCraft(helper, styleWith(colored(helper, null), new ItemStack(Items.ECHO_SHARD)));
		helper.assertTrue(craft(helper, mortarWith(new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.ECHO_SHARD))).get(TrimsGaloreComponents.STYLE.get()) != null, "raw gold not styled");
		ItemStack out = gemCraft(helper, new ItemStack(TrimsGaloreItems.STYLISH_GEM.get()), gold);
		helper.assertTrue(out.is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getCount() == 1, "crafted " + out);
		helper.assertTrue(out.get(TrimsGaloreComponents.DUST.get()) == null, "special echoing dust has a composition");
		helper.assertTrue(out.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("echoing")), "style " + out.get(TrimsGaloreComponents.STYLE.get()));
		helper.assertTrue(gold.getCount() == 1 && DustComposition.of(TrimMaterials.GOLD).equals(gold.get(TrimsGaloreComponents.DUST.get()))
			&& gold.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("echoing")), "gold echoing " + gold);
		// Effect is data: echoing on block/sculk.
		StyleEffect effect = style(helper, "echoing").value().effect();
		helper.assertTrue(effect.equals(new StyleEffect.Echoing()), "effect " + effect);
		helper.assertTrue(style(helper, "echoing").value().special(), "echoing is not special");

		// Smithing copies the style: special dust gives palette None + echoing; colored dust keeps its palette.
		ServerPlayer player = Knows.player(helper);
		for (ItemStack dust : new ItemStack[] {out, gold}) {
			SmithingMenu menu = new SmithingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
			menu.getSlot(SmithingMenu.TEMPLATE_SLOT).set(new ItemStack(Items.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE));
			menu.getSlot(SmithingMenu.BASE_SLOT).set(new ItemStack(Items.DIAMOND_CHESTPLATE));
			menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).set(dust);
			menu.slotsChanged(menu.getSlot(SmithingMenu.BASE_SLOT).container);
			TrimsGaloreTrim trim = menu.getSlot(SmithingMenu.RESULT_SLOT).getItem().get(TrimsGaloreComponents.TRIM.get());
			helper.assertTrue(trim != null && trim.style().isPresent() && trim.style().get().is(TrimsGalore.id("echoing")), "smithing style " + trim);
			helper.assertTrue(dust == out ? trim.palette() instanceof PaletteSource.None : trim.palette() instanceof PaletteSource.Blend, "palette " + trim.palette());
		}
		// Tooltips: dust says Special, armor says Material: Sculk.
		String dustText = tooltip(helper, out);
		helper.assertTrue(dustText.contains("Special") && dustText.contains("Style: Echoing"), "dust tooltip:\n" + dustText);
		ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
		armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern(helper.getLevel().registryAccess()), new PaletteSource.None(),
			Optional.of(style(helper, "echoing"))));
		String armorText = tooltip(helper, armor);
		helper.assertTrue(armorText.contains("Material: Sculk") && armorText.contains("Style: Echoing"), "armor tooltip:\n" + armorText);
		helper.succeed();
	}

	@GameTest
	public void slimeBallStylesSlimeDustAndGemWashesSlimeAndPulsingToSpecial(GameTestHelper helper) {
		// Mortar + dust + slimeball = slime dust (styling recipe); a gem washes slime and pulsing dust to special dust.
		ItemStack slime = styleCraft(helper, styleWith(colored(helper, null), new ItemStack(Items.SLIME_BALL)));
		helper.assertTrue(slime.is(TrimsGaloreItems.TRIMMING_DUST.get()) && slime.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("slime")),
			"slime dust " + slime);
		helper.assertTrue(craft(helper, mortarWith(new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.SLIME_BALL))).get(TrimsGaloreComponents.STYLE.get()) != null, "raw gold not styled");
		StyleEffect effect = style(helper, "slime").value().effect();
		helper.assertTrue(effect.equals(new StyleEffect.Slime(60, 24f, 0.3f)), "slime defaults " + effect);
		helper.assertTrue(style(helper, "slime").value().special(), "slime is not special");
		helper.assertTrue(style(helper, "pulsing").value().special(), "pulsing is not special");

		ItemStack pulsing = styleCraft(helper, styleWith(colored(helper, null), new ItemStack(Items.BLAZE_POWDER)));
		for (ItemStack dust : new ItemStack[] {slime, pulsing}) {
			ItemStack out = gemCraft(helper, new ItemStack(TrimsGaloreItems.STYLISH_GEM.get()), dust);
			helper.assertTrue(out.is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getCount() == 1 && out.get(TrimsGaloreComponents.DUST.get()) == null,
				"special dust " + out);
			helper.assertTrue(out.get(TrimsGaloreComponents.STYLE.get()).style().equals(dust.get(TrimsGaloreComponents.STYLE.get()).style()),
				"style kept " + out.get(TrimsGaloreComponents.STYLE.get()));
		}
		ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
		for (String[] e : new String[][] {{"slime", "Material: Ooze"}, {"pulsing", "Material: Rainbow"}}) {
			armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern(helper.getLevel().registryAccess()), new PaletteSource.None(),
				Optional.of(style(helper, e[0]))));
			String text = tooltip(helper, armor);
			helper.assertTrue(text.contains(e[1]), e[0] + " armor tooltip:\n" + text);
		}
		helper.succeed();
	}
}
