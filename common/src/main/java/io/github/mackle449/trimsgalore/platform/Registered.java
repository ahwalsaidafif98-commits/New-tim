package io.github.mackle449.trimsgalore.platform;

import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/** A registered object, read with {@link #get()} at use time, never in a static initializer. */
public interface Registered<T> extends Supplier<T> {
	/**
	 * The registered object. Implementations that defer registration throw {@link IllegalStateException} naming the id
	 * when this is called before it; the Fabric one never does.
	 */
	@Override
	T get();

	/** The registry key of this entry. */
	ResourceKey<? super T> key();

	/** The id of this entry. */
	default Identifier id() {
		return key().identifier();
	}
}
