package io.github.mackle449.trimsgalore.platform;

import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/** Registers objects in vanilla registries the way the loader requires. */
public interface RegistrationHooks {
	/**
	 * Registers the factory's result under {@code id}. The factory runs once, in the loader's registration window. It
	 * may call {@code .get()} on entries registered first: data components before items, blocks before items, blocks
	 * before block entity types. Never call {@code .get()} in a static initializer or in an argument evaluated there.
	 */
	<T, V extends T> Registered<V> register(ResourceKey<? extends Registry<T>> registry, Identifier id, Supplier<V> factory);
}
