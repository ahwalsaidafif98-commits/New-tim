package io.github.mackle449.trimsgalore.neoforge.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.config.TrimsGaloreConfig;
import io.github.mackle449.trimsgalore.platform.Services;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** {@code trimsgalore:config_flag}: loads a resource only when {@code useObsidianInsteadOfCryingObsidian} equals {@code value}. */
public record ConfigFlagCondition(boolean value) implements ICondition {
	public static final MapCodec<ConfigFlagCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		Codec.BOOL.fieldOf("value").forGetter(ConfigFlagCondition::value)).apply(i, ConfigFlagCondition::new));

	public static void register() {
		Services.REGISTRATION.register(NeoForgeRegistries.Keys.CONDITION_CODECS, TrimsGalore.id("config_flag"), () -> CODEC);
	}

	@Override
	public boolean test(IContext context) {
		return TrimsGaloreConfig.useObsidian() == value;
	}

	@Override
	public MapCodec<? extends ICondition> codec() {
		return CODEC;
	}
}
