package io.github.mackle449.trimsgalore.platform;

/**
 * Client-side services, held apart from {@link Services} because a dedicated server has no client implementation
 * to load. Client only: never touch this class from common server code.
 */
public final class ClientServices {
	private ClientServices() {
	}

	public static final ClientNetworkHooks NETWORK = Services.load(ClientNetworkHooks.class);
	public static final ClientEventHooks EVENTS = Services.load(ClientEventHooks.class);
	public static final ClientRenderHooks RENDER = Services.load(ClientRenderHooks.class);
}
