package io.github.mackle449.trimsgalore.platform.neoforge;

import io.github.mackle449.trimsgalore.platform.Registered;
import io.github.mackle449.trimsgalore.platform.RegistrationHooks;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** One {@link DeferredRegister} per registry, made on first use and registered on the mod bus then. */
public final class NeoForgeRegistrationHooks implements RegistrationHooks {
	private final Map<ResourceKey<?>, DeferredRegister<?>> registers = new HashMap<>();

	public NeoForgeRegistrationHooks() {
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T, V extends T> Registered<V> register(ResourceKey<? extends Registry<T>> registry, Identifier id, Supplier<V> factory) {
		var bus = NeoForgeBus.mod();
		DeferredRegister<T> register = (DeferredRegister<T>) registers.computeIfAbsent(registry, key -> {
			DeferredRegister<T> created = DeferredRegister.create(registry, id.getNamespace());
			created.register(bus);
			return created;
		});
		if (!register.getNamespace().equals(id.getNamespace())) {
			throw new IllegalArgumentException("One namespace per registry: " + id + " in " + register.getNamespace());
		}
		return new Entry<>(register.register(id.getPath(), factory));
	}

	private record Entry<T, V extends T>(DeferredHolder<T, V> holder) implements Registered<V> {
		@Override
		public V get() {
			if (!holder.isBound()) {
				throw new IllegalStateException(holder.getId() + " is not registered yet");
			}
			return holder.get();
		}

		@Override
		public ResourceKey<? super V> key() {
			return holder.key();
		}
	}
}
