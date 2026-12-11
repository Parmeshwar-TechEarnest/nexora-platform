package com.platform.config;

import java.util.ArrayList;
import java.util.List;

public final class LiveSecrets {

	private LiveSecrets() {
	}

	public static void requireForExternalDatabase() {
		List<String> messages = missingMessages(
				System.getenv("PLATFORM_DB_USER"),
				System.getenv("PLATFORM_DB_PASSWORD"),
				System.getenv("PLATFORM_OPERATOR_PASSWORD")
		);
		if (!messages.isEmpty()) {
			throw new IllegalStateException(String.join(System.lineSeparator(), messages));
		}
	}

	static List<String> missingMessages(String databaseUser, String databasePassword, String operatorPassword) {
		List<String> messages = new ArrayList<>();
		if (blank(databaseUser)) {
			messages.add("Set PLATFORM_DB_USER before starting the live API");
		}
		if (blank(databasePassword)) {
			messages.add("Set PLATFORM_DB_PASSWORD before starting the live API");
		}
		if (blank(operatorPassword)) {
			messages.add("Set PLATFORM_OPERATOR_PASSWORD before starting the live API");
		}
		return messages;
	}

	private static boolean blank(String value) {
		return value == null || value.isBlank();
	}

}