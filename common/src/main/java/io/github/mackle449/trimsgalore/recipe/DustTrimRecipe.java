package io.github.mackle449.trimsgalore.recipe;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import io.github.mackle449.trimsgalore.trim.TunedDust;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleSmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import net.minecraft.world.item.equipment.trim.TrimPattern;

/**
 * Trimming dust as the trim material at the smithing table: the same shape as vanilla {@code SmithingTrimRecipe}
 * (template, base, addition, pattern). The result carries {@code trimsgalore:trim} with a Blend palette of the
 * dust's composition and never {@code minecraft:trim}. Special dust (a style with {@code special}, no
 * composition) gives {@link PaletteSource.None} with its style.
 */
public class DustTrimRecipe extends SimpleSmithingRecipe {
	public static final MapCodec<DustTrimRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		Recipe.CommonInfo.MAP_CODEC.forGetter(r -> r.commonInfo),
		Ingredient.CODEC.fieldOf("template").forGetter(r -> r.template),
		Ingredient.CODEC.fieldOf("base").forGetter(r -> r.base),
		Ingredient.CODEC.fieldOf("addition").forGetter(r -> r.addition),
		TrimPattern.CODEC.fieldOf("pattern").forGetter(r -> r.pattern)
	).apply(i, DustTrimRecipe::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, DustTrimRecipe> STREAM_CODEC = StreamCodec.composite(
		Recipe.CommonInfo.STREAM_CODEC, r -> r.commonInfo,
		Ingredient.CONTENTS_STREAM_CODEC, r -> r.template,
		Ingredient.CONTENTS_STREAM_CODEC, r -> r.base,
		Ingredient.CONTENTS_STREAM_CODEC, r -> r.addition,
		TrimPattern.STREAM_CODEC, r -> r.pattern,
		DustTrimRecipe::new);

	public static final RecipeSerializer<DustTrimRecipe> SERIALIZER = new RecipeSerializer<>(MAP_CODEC, STREAM_CODEC);

	private final Ingredient template;
	private final Ingredient base;
	private final Ingredient addition;
	private final Holder<TrimPattern> pattern;

	public DustTrimRecipe(Recipe.CommonInfo commonInfo, Ingredient template, Ingredient base, Ingredient addition,
			Holder<TrimPattern> pattern) {
		super(commonInfo);
		this.template = template;
		this.base = base;
		this.addition = addition;
		this.pattern = pattern;
	}

	@Override
	public ItemStack assemble(SmithingRecipeInput input) {
		return applyDust(input.base(), input.addition(), pattern);
	}

	/** EMPTY if the dust has neither a composition nor a special style, or the base already carries this exact pattern, composition and style. */
	public static ItemStack applyDust(ItemStack base, ItemStack dust, Holder<TrimPattern> pattern) {
		return dustTrim(dust, new PatternSource.Vanilla(pattern)).map(trim -> applyTrim(base, trim)).orElse(ItemStack.EMPTY);
	}

	/** The trim this dust makes with {@code pattern}: its composition as a Blend palette (or None for special dust) and its style; empty if it has neither. */
	public static Optional<TrimsGaloreTrim> dustTrim(ItemStack dust, PatternSource pattern) {
		DustComposition composition = dust.get(TrimsGaloreComponents.DUST.get());
		TrimStyleComponent component = dust.get(TrimsGaloreComponents.STYLE.get());
		Optional<Holder<TrimStyle>> style = component == null ? Optional.empty() : component.style();
		boolean glow = component != null && component.glow();
		PaletteSource palette;
		TunedDust tuned = dust.get(TrimsGaloreComponents.TUNED.get());
		if (tuned != null && (tuned.palette().isPresent() || style.isPresent() && style.get().value().special())) {
			// Dust Tuner dust: its own colors (or a modified special dust's preset) and advanced settings
			PaletteSource colors = tuned.palette().<PaletteSource>map(PaletteSource.Colors::new).orElseGet(PaletteSource.None::new);
			return Optional.of(new TrimsGaloreTrim(pattern, colors, style, glow, tuned.params()).sanitized());
		}
		if (composition != null) {
			palette = new PaletteSource.Blend(composition);
		} else if (style.isPresent() && style.get().value().special()) {
			palette = new PaletteSource.None(); // special dust: the style supplies the colors
		} else {
			return Optional.empty();
		}
		return Optional.of(new TrimsGaloreTrim(pattern, palette, style, glow)); // style and glow both copy from the dust
	}

	/** A one-item copy of {@code base} wearing {@code trim} (never {@code minecraft:trim}); EMPTY if it already has exactly this trim. */
	public static ItemStack applyTrim(ItemStack base, TrimsGaloreTrim trim) {
		if (trim.equals(base.get(TrimsGaloreComponents.TRIM.get()))) {
			return ItemStack.EMPTY;
		}
		ItemStack result = base.copyWithCount(1);
		result.set(TrimsGaloreComponents.TRIM.get(), trim);
		result.remove(DataComponents.TRIM);
		return result;
	}

	public Holder<TrimPattern> pattern() {
		return pattern;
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
	public RecipeSerializer<DustTrimRecipe> getSerializer() {
		return SERIALIZER;
	}

	@Override
	protected PlacementInfo createPlacementInfo() {
		return PlacementInfo.create(List.of(template, base, addition));
	}

	/** The recipe book shows the base as the result: vanilla's demo slot needs a vanilla trim material. */
	@Override
	public List<RecipeDisplay> display() {
		return List.of(new SmithingRecipeDisplay(
			template.display(), base.display(), addition.display(),
			base.display(), new SlotDisplay.ItemSlotDisplay(Items.SMITHING_TABLE)));
	}
}
