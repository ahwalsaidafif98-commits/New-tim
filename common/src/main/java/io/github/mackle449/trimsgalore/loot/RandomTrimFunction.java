package io.github.mackle449.trimsgalore.loot;

import io.github.mackle449.trimsgalore.platform.Services;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.TrimsGalore;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * {@code trimsgalore:random_trim}: puts a plain vanilla {@code minecraft:trim} (no style, no glow, nothing of ours)
 * with a random pattern and material on the stack; vanilla {@code set_components} can't randomize. Optional
 * {@code patterns} / {@code materials} are trim pattern / material tags to pick from; absent = every registered
 * entry in the {@code minecraft} namespace (so our coal material is not rolled; a tag may include it).
 * Picks from the registries at roll time (sorted by id, so a seeded roll is reproducible); an empty or missing tag
 * leaves the stack untrimmed.
 */
public class RandomTrimFunction extends LootItemConditionalFunction {
	public static final MapCodec<RandomTrimFunction> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
		TagKey.hashedCodec(Registries.TRIM_PATTERN).optionalFieldOf("patterns").forGetter(f -> f.patterns),
		TagKey.hashedCodec(Registries.TRIM_MATERIAL).optionalFieldOf("materials").forGetter(f -> f.materials)
	)).apply(i, RandomTrimFunction::new));

	private final Optional<TagKey<TrimPattern>> patterns;
	private final Optional<TagKey<TrimMaterial>> materials;

	private RandomTrimFunction(Optional<Holder<LootItemCondition>> conditions, Optional<TagKey<TrimPattern>> patterns,
		Optional<TagKey<TrimMaterial>> materials) {
		super(conditions);
		this.patterns = patterns;
		this.materials = materials;
	}

	public static void register() {
		Services.REGISTRATION.register(Registries.LOOT_FUNCTION_TYPE, TrimsGalore.id("random_trim"), () -> MAP_CODEC);
	}

	@Override
	public MapCodec<RandomTrimFunction> codec() {
		return MAP_CODEC;
	}

	@Override
	protected ItemStack run(ItemStack stack, LootContext context) {
		HolderLookup.Provider access = context.getLevel().registryAccess();
		List<Holder<TrimPattern>> patternChoices = choices(access.lookupOrThrow(Registries.TRIM_PATTERN), patterns);
		List<Holder<TrimMaterial>> materialChoices = choices(access.lookupOrThrow(Registries.TRIM_MATERIAL), materials);
		if (patternChoices.isEmpty() || materialChoices.isEmpty()) {
			return stack;
		}
		var random = context.getRandom();
		stack.set(DataComponents.TRIM, new ArmorTrim(materialChoices.get(random.nextInt(materialChoices.size())),
			patternChoices.get(random.nextInt(patternChoices.size()))));
		return stack;
	}

	private static <T> List<Holder<T>> choices(HolderLookup.RegistryLookup<T> registry, Optional<TagKey<T>> tag) {
		Stream<Holder<T>> stream = tag.isPresent()
			? registry.get(tag.get()).map(set -> set.stream().map(h -> (Holder<T>) h)).orElseGet(Stream::empty)
			: registry.listElements().map(h -> (Holder<T>) h)
				.filter(h -> h.unwrapKey().map(k -> k.identifier().getNamespace().equals("minecraft")).orElse(false));
		return stream.sorted(Comparator.comparing(h -> h.unwrapKey().map(ResourceKey::identifier).map(Object::toString).orElse(""))).toList();
	}
}
