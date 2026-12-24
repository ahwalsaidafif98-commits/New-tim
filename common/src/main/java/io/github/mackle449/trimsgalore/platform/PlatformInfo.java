package io.github.mackle449.trimsgalore.platform;

import java.nio.file.Path;

/** Facts about the running mod loader. */
public interface PlatformInfo {
	/** The loader's config directory. */
	Path configDir();

	/** Whether a mod with this id is loaded. */
	boolean isModLoaded(String modId);

	/** Whether the game runs from a development environment. */
	boolean isDevelopmentEnvironment();
}
