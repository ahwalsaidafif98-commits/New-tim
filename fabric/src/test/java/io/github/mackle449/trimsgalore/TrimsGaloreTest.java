package io.github.mackle449.trimsgalore;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TrimsGaloreTest {
	@Test
	void idUsesModNamespace() {
		var id = TrimsGalore.id("example");
		assertEquals("trimsgalore", id.getNamespace());
		assertEquals("example", id.getPath());
	}
}
