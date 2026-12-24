package io.github.mackle449.trimsgalore.station;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DesignWriterNamingTest {
	@Test
	void unnamedDesignsGetNumberedNames() {
		assertEquals("Design 1", DesignWriter.defaultName(1));
		assertEquals("Design 12", DesignWriter.defaultName(12));
	}
}
