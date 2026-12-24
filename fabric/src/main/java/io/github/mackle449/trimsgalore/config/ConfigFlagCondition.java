package io.github.mackle449.trimsgalore.config;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.TrimsGalore;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
import net.minecraft.resources.RegistryOps;

/** {@code trimsgalore:config_flag}: loads a resource only when {@code useObsidianInsteadOfCryingObsidian} equals {@code value}. */
public record ConfigFlagCondition(boolean value) implements ResourceCondition {
	public static final MapCodec<ConfigFlagCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		com.mojang.serialization.Codec.BOOL.fieldOf("value").forGetter(ConfigFlagCondition::value)).apply(i, ConfigFlagCondition::new));
	public static final ResourceConditionType<ConfigFlagCondition> TYPE = ResourceConditionType.create(TrimsGalore.id("config_flag"), CODEC);

	public static void register() {
		ResourceConditions.register(TYPE);
	}

	@Override
	public ResourceConditionType<?> getType() {
		return TYPE;
	}

	@Override
	public boolean test(RegistryOps.RegistryInfoLookup registryInfo) {
		return TrimsGaloreConfig.useObsidian() == value;
	}
}
