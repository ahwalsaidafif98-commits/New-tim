package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.command.TrimsGaloreCommands;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTestPalettes;
import io.github.mackle449.trimsgalore.trim.ResolvedTrim;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimResolver;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

public class TrimsGaloreGameTests {
	private static final TrimPalette PALETTE = TrimPalette.of(
		0xFFFF69B4, 0xFFE0509A, 0xFFC03C80, 0xFFA02A68, 0xFF801C50, 0xFF601040, 0xFF400830, 0xFF200420);

	private static Holder<TrimPattern> pattern(RegistryAccess access) {
		return access.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY);
	}

	private static Holder<TrimMaterial> material(RegistryAccess access) {
		return access.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.GOLD);
	}

	@GameTest
	public void emptyStructure(GameTestHelper helper) {
		helper.succeed();
	}

	@GameTest
	public void customComponentSurvivesSaveLoad(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		var ops = access.createSerializationContext(NbtOps.INSTANCE);
		TrimsGaloreTrim trim = new TrimsGaloreTrim(pattern(access), new PaletteSource.Colors(PALETTE), Optional.empty());
		ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);
		stack.set(TrimsGaloreComponents.TRIM.get(), trim);

		Tag saved = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
		ItemStack loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();

		helper.assertTrue(trim.equals(loaded.get(TrimsGaloreComponents.TRIM.get())), "component changed across save/load");
		ResolvedTrim resolved = TrimResolver.resolve(loaded).orElse(null);
		helper.assertTrue(resolved != null, "resolver returned empty for custom trim");
		helper.assertTrue(resolved.pattern().equals(trim.pattern())
			&& resolved.palette().equals(trim.palette())
			&& resolved.style().equals(trim.style()), "resolved values differ");
		helper.succeed();
	}

	@GameTest
	public void trimStreamCodecRoundTrip(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		for (PaletteSource source : new PaletteSource[] {
			new PaletteSource.Colors(PALETTE),
			new PaletteSource.Ref(material(access).value().paletteId())}) {
			TrimsGaloreTrim trim = new TrimsGaloreTrim(pattern(access), source, Optional.empty());
			RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
			TrimsGaloreTrim.STREAM_CODEC.encode(buf, trim);
			helper.assertTrue(trim.equals(TrimsGaloreTrim.STREAM_CODEC.decode(buf)), "stream codec changed " + source);
		}
		helper.succeed();
	}

	@GameTest
	public void vanillaTrimResolvesToRef(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		Holder<TrimMaterial> material = material(access);
		ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);
		stack.set(DataComponents.TRIM, new ArmorTrim(material, pattern(access)));

		ResolvedTrim resolved = TrimResolver.resolve(stack).orElse(null);
		helper.assertTrue(resolved != null, "resolver returned empty for vanilla trim");
		helper.assertTrue(resolved.palette().equals(new PaletteSource.Ref(material.value().paletteId())), "palette is not Ref(material palette)");
		helper.assertTrue(resolved.pattern().equals(new PatternSource.Vanilla(pattern(access))) && resolved.style().isEmpty(), "pattern/style wrong");
		helper.succeed();
	}

	@GameTest
	public void ourTrimWinsOverVanilla(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);
		stack.set(DataComponents.TRIM, new ArmorTrim(material(access), pattern(access)));
		Holder<TrimPattern> ourPattern = access.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.COAST);
		stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(ourPattern, new PaletteSource.Colors(PALETTE), Optional.empty()));

		ResolvedTrim resolved = TrimResolver.resolve(stack).orElse(null);
		helper.assertTrue(resolved != null, "resolver returned empty");
		helper.assertTrue(resolved.palette().equals(new PaletteSource.Colors(PALETTE)) && resolved.pattern().equals(new PatternSource.Vanilla(ourPattern)), "vanilla trim won over ours");
		helper.succeed();
	}

	@GameTest
	public void noTrimResolvesEmpty(GameTestHelper helper) {
		helper.assertTrue(TrimResolver.resolve(new ItemStack(Items.IRON_CHESTPLATE)).isEmpty(), "expected empty");
		helper.succeed();
	}

	@GameTest
	public void commandSetterPutsResolvableColorsTrimOnChestplate(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		Holder<TrimPattern> coast = access.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.COAST);
		PaletteSource palette = new PaletteSource.Colors(TrimsGaloreTestPalettes.HOT_PINK);
		ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);

		helper.assertTrue(TrimsGaloreCommands.applyTrim(stack, coast, palette), "setter refused a chestplate");
		ResolvedTrim resolved = TrimResolver.resolve(stack).orElse(null);
		helper.assertTrue(resolved != null && resolved.pattern().equals(new PatternSource.Vanilla(coast)) && resolved.palette().equals(palette),
			"chestplate did not resolve to the Colors trim");
		helper.assertTrue(!TrimsGaloreCommands.applyTrim(ItemStack.EMPTY, coast, palette), "setter accepted an empty stack");
		helper.succeed();
	}

	@GameTest
	public void dustComponentSurvivesSaveLoad(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		var ops = access.createSerializationContext(NbtOps.INSTANCE);
		DustComposition dust = DustComposition.blend(java.util.List.of(
			DustComposition.of(TrimMaterials.GOLD), DustComposition.of(TrimMaterials.DIAMOND), DustComposition.of(TrimMaterials.IRON)));
		ItemStack stack = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get(), 3);
		stack.set(TrimsGaloreComponents.DUST.get(), dust);

		Tag saved = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
		ItemStack loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();

		helper.assertTrue(dust.equals(loaded.get(TrimsGaloreComponents.DUST.get())), "dust composition changed across save/load");
		helper.assertTrue(loaded.getCount() == 3 && loaded.is(TrimsGaloreItems.TRIMMING_DUST.get()), "stack changed across save/load");
		helper.assertTrue(ItemStack.isSameItemSameComponents(stack, loaded), "reloaded dust no longer stacks with the original");
		helper.succeed();
	}

	@GameTest
	public void dustTooltipListsMaterials(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		ItemStack stack = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		stack.set(TrimsGaloreComponents.DUST.get(), DustComposition.blend(java.util.List.of(
			DustComposition.of(TrimMaterials.GOLD), DustComposition.of(TrimMaterials.DIAMOND))));

		var lines = stack.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(access), null,
			net.minecraft.world.item.TooltipFlag.NORMAL);
		String text = lines.stream().map(c -> c.getString()).collect(java.util.stream.Collectors.joining("|"));
		helper.assertTrue(text.contains("50% "), "tooltip has no percentage: " + text);
		helper.assertTrue(text.contains(material(access).value().description().getString()), "tooltip has no material name: " + text);
		helper.succeed();
	}
}
