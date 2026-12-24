package io.github.mackle449.trimsgalore.trim;

import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.platform.Registered;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.TrimsGalore;
import java.util.Optional;
import net.minecraft.advancements.predicates.SingleComponentItemPredicate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.predicates.DataComponentPredicate;
import net.minecraft.core.registries.Registries;

/**
 * Item predicate {@code trimsgalore:trim}: matches our trim component, with {@code glow} (optional) also its glow flag.
 * A vanilla-only trim never matches. Used by data: the LambDynamicLights source in
 * {@code assets/trimsgalore/dynamiclights/item/}.
 */
public record TrimsGaloreTrimPredicate(Optional<Boolean> glow) implements SingleComponentItemPredicate<TrimsGaloreTrim> {
	public static final Codec<TrimsGaloreTrimPredicate> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.BOOL.optionalFieldOf("glow").forGetter(TrimsGaloreTrimPredicate::glow)
	).apply(i, TrimsGaloreTrimPredicate::new));

	public static final Registered<DataComponentPredicate.Type<TrimsGaloreTrimPredicate>> TYPE = Services.REGISTRATION.register(
		Registries.DATA_COMPONENT_PREDICATE_TYPE,
		TrimsGalore.id("trim"),
		() -> new DataComponentPredicate.ConcreteType<>(CODEC));

	@Override
	public DataComponentType<TrimsGaloreTrim> componentType() {
		return TrimsGaloreComponents.TRIM.get();
	}

	@Override
	public boolean matches(TrimsGaloreTrim trim) {
		return glow.isEmpty() || glow.get() == trim.glow();
	}

	/** Forces class initialization, which registers the type. */
	static void register() {
	}
}
