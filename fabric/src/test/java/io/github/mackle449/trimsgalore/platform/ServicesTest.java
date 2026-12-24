package io.github.mackle449.trimsgalore.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ServicesTest {
	interface NoProvider {
	}

	@Test
	void missingProviderThrowsNamingTheType() {
		var e = assertThrows(IllegalStateException.class, () -> Services.load(NoProvider.class));
		assertTrue(e.getMessage().contains(NoProvider.class.getName()));
	}

	@Test
	void fabricImplementationsAreLoaded() {
		for (Object service : new Object[] {Services.PLATFORM, Services.CONTENT, Services.DATA, Services.REGISTRATION,
			Services.NETWORK, Services.PLAYER_DATA, Services.MENUS, Services.SERVER_EVENTS}) {
			assertEquals("io.github.mackle449.trimsgalore.platform.fabric", service.getClass().getPackageName());
		}
	}
}
