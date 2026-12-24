package io.github.mackle449.trimsgalore.platform;

import java.util.ServiceLoader;

/** Loads a loader-specific implementation registered in that loader's {@code META-INF/services}. */
public final class Services {
	private Services() {
	}

	public static final PlatformInfo PLATFORM = load(PlatformInfo.class);
	public static final ContentHooks CONTENT = load(ContentHooks.class);
	public static final DataHooks DATA = load(DataHooks.class);
	public static final RegistrationHooks REGISTRATION = load(RegistrationHooks.class);
	public static final NetworkHooks NETWORK = load(NetworkHooks.class);
	public static final PlayerDataHooks PLAYER_DATA = load(PlayerDataHooks.class);
	public static final MenuHooks MENUS = load(MenuHooks.class);
	public static final ServerEventHooks SERVER_EVENTS = load(ServerEventHooks.class);

	public static <T> T load(Class<T> type) {
		return ServiceLoader.load(type, Services.class.getClassLoader()).findFirst()
				.orElseThrow(() -> new IllegalStateException("No service implementation for " + type.getName()));
	}
}
