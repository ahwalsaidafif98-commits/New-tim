package io.github.mackle449.trimsgalore.client.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TrimsGaloreClientConfigTest {
	@Test
	void writtenTextRoundTrips() {
		assertFalse(TrimsGaloreClientConfig.parseReduceEffects(TrimsGaloreClientConfig.text(false)));
		assertTrue(TrimsGaloreClientConfig.parseReduceEffects(TrimsGaloreClientConfig.text(true)));
	}

	@Test
	void flagOn() {
		assertTrue(TrimsGaloreClientConfig.parseReduceEffects("{\"reduceTrimEffects\": true}"));
	}

	@Test
	void missingKeyWrongTypeAndBadJsonUseDefaults() {
		assertFalse(TrimsGaloreClientConfig.parseReduceEffects("{}"));
		assertFalse(TrimsGaloreClientConfig.parseReduceEffects("{not json"));
		assertFalse(TrimsGaloreClientConfig.parseReduceEffects(""));
		assertFalse(TrimsGaloreClientConfig.parseReduceEffects("[true]"));
		assertFalse(TrimsGaloreClientConfig.parseReduceEffects("{\"reduceTrimEffects\": \"yes\"}"));
		assertFalse(TrimsGaloreClientConfig.parseReduceEffects("{\"reduceTrimEffects\": 1}"));
	}
}
