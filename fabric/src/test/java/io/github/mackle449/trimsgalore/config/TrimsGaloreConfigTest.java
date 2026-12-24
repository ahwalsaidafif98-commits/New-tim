package io.github.mackle449.trimsgalore.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.mackle449.trimsgalore.config.TrimsGaloreConfig.Values;
import org.junit.jupiter.api.Test;

class TrimsGaloreConfigTest {
	@Test
	void defaultTextParsesToTheDefaults() {
		assertEquals(new Values(false, true), TrimsGaloreConfig.parse(TrimsGaloreConfig.defaultText()));
	}

	@Test
	void eachFlagReadsOnItsOwn() {
		assertEquals(new Values(true, true), TrimsGaloreConfig.parse("{\"useObsidianInsteadOfCryingObsidian\": true}"));
		assertEquals(new Values(false, false), TrimsGaloreConfig.parse("{\"requireKnowledge\": false}"));
		assertEquals(new Values(true, true),
			TrimsGaloreConfig.parse("{\"useObsidianInsteadOfCryingObsidian\": true, \"requireKnowledge\": \"no\"}"));
	}

	@Test
	void missingKeysAndBadJsonUseDefaults() {
		for (String json : new String[] {"{}", "{not json", "", "[1, 2]", "{\"useObsidianInsteadOfCryingObsidian\": \"yes\"}"}) {
			assertEquals(Values.DEFAULTS, TrimsGaloreConfig.parse(json), json);
		}
	}
}
