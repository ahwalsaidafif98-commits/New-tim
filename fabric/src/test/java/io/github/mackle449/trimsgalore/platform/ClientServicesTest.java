package io.github.mackle449.trimsgalore.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

class ClientServicesTest {
	private static final String FABRIC = "io.github.mackle449.trimsgalore.platform.fabric";

	@Test
	void clientServicesLoadTheFabricImplementations() {
		for (Object service : new Object[] {ClientServices.NETWORK, ClientServices.EVENTS, ClientServices.RENDER}) {
			assertNotNull(service);
			assertEquals(FABRIC, service.getClass().getPackageName());
		}
	}
}
