package io.github.mackle449.trimsgalore.recipe;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleSmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.level.Level;

/**
 * A written trim template at the smithing table: template + trimmable armor + a trim material or trimming dust gives
 * the armor with {@code trimsgalore:trim} whose pattern is {@link PatternSource.Design} of the design's part for the
 * armor's slot (never {@code minecraft:trim}). Vanilla smithing consumes the template slot, so the template is used
 * up. Dust makes the palette and style as in {@link DustTrimRecipe}; a material gives a {@code Ref} palette.
 * It does not match armor whose slot has nothing drawn in the design, or a template without a design.
 */
public class DesignTrimRecipe extends SimpleSmithingRecipe {
	public static final MapCodec<DesignTrimRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		Recipe.CommonInfo.MAP_CODEC.forGetter(r -> r.commonInfo),
		Ingredient.CODEC.fieldOf("template").forGetter(r -> r.template),
		Ingredient.CODEC.fieldOf("base").forGetter(r -> r.base),
		Ingredient.CODEC.fieldOf("addition").forGetter(r -> r.addition)
	).apply(i, DesignTrimRecipe::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, DesignTrimRecipe> STREAM_CODEC = StreamCodec.composite(
		Recipe.CommonInfo.STREAM_CODEC, r -> r.commonInfo,
		Ingredient.CONTENTS_STREAM_CODEC, r -> r.template,
		Ingredient.CONTENTS_STREAM_CODEC, r -> r.base,
		Ingredient.CONTENTS_STREAM_CODEC, r -> r.addition,
		DesignTrimRecipe::new);

	public static final RecipeSerializer<DesignTrimRecipe> SERIALIZER = new RecipeSerializer<>(MAP_CODEC, STREAM_CODEC);

	private final Ingredient template;
	private final Ingredient base;
	private final Ingredient addition;

	public DesignTrimRecipe(Recipe.CommonInfo commonInfo, Ingredient template, Ingredient base, Ingredient addition) {
		super(commonInfo);
		this.template = template;
		this.base = base;
		this.addition = addition;
	}

	@Override
	public boolean matches(SmithingRecipeInput input, Level level) {
		return template.test(input.template()) && base.test(input.base()) && addition.test(input.addition())
			&& trimFor(input).isPresent();
	}

	@Override
	public ItemStack assemble(SmithingRecipeInput input) {
		return trimFor(input).map(trim -> DustTrimRecipe.applyTrim(input.base(), trim)).orElse(ItemStack.EMPTY);
	}

	/** The trim to apply, or empty if the template has no design, the slot has no part, or the addition gives no palette. */
	private static Optional<TrimsGaloreTrim> trimFor(SmithingRecipeInput input) {
		TrimDesign design = input.template().get(TrimsGaloreComponents.DESIGN.get());
		Equippable equippable = input.base().get(DataComponents.EQUIPPABLE);
		if (design == null || equippable == null) {
			return Optional.empty();
		}
		EquipmentSlot slot = equippable.slot();
		return design.partFor(slot).flatMap(part -> {
			PatternSource pattern = new PatternSource.Design(part);
			ItemStack addition = input.addition();
			Holder<TrimMaterial> material = addition.get(DataComponents.PROVIDES_TRIM_MATERIAL);
			if (material != null) {
				return Optional.of(new TrimsGaloreTrim(pattern, new PaletteSource.Ref(material.value().paletteId()), Optional.empty()));
			}
			return DustTrimRecipe.dustTrim(addition, pattern);
		});
	}

	@Override
	public Optional<Ingredient> templateIngredient() {
		return Optional.of(template);
	}

	@Override
	public Ingredient baseIngredient() {
		return base;
	}

	@Override
	public Optional<Ingredient> additionIngredient() {
		return Optional.of(addition);
	}

	@Override
	public RecipeSerializer<DesignTrimRecipe> getSerializer() {
		return SERIALIZER;
	}

	@Override
	protected PlacementInfo createPlacementInfo() {
		return PlacementInfo.create(List.of(template, base, addition));
	}

	/** The recipe book shows the base as the result, like {@link DustTrimRecipe}. */
	@Override
	public List<RecipeDisplay> display() {
		return List.of(new SmithingRecipeDisplay(
			template.display(), base.display(), addition.display(),
			base.display(), new SlotDisplay.ItemSlotDisplay(Items.SMITHING_TABLE)));
	}
}
