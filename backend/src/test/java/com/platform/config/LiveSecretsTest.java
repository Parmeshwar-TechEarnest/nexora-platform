package com.platform.config;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiveSecretsTest {

	@Test
	void missingCredentialsListEachRequiredVariable() {
		List<String> messages = LiveSecrets.missingMessages(null, null, null);
		assertEquals(3, messages.size());
		assertTrue(messages.contains("Set PLATFORM_DB_USER before starting the live API"));
		assertTrue(messages.contains("Set PLATFORM_DB_PASSWORD before starting the live API"));
		assertTrue(messages.contains("Set PLATFORM_OPERATOR_PASSWORD before starting the live API"));
	}

	@Test
	void blankValuesCountAsMissing() {
		List<String> messages = LiveSecrets.missingMessages("  ", "\t", "");
		assertEquals(3, messages.size());
	}

	@Test
	void allValuesPresentProduceNoMessages() {
		List<String> messages = LiveSecrets.missingMessages("platform", "platform", "operator123");
		assertTrue(messages.isEmpty());
	}

}