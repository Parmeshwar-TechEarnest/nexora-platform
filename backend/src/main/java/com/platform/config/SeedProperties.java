package com.platform.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "platform.seed")
public record SeedProperties(
		boolean rehearsal,
		String instanceName,
		String instanceSlug,
		String adminUsername,
		String adminPassword,
		String adminDisplayName,
		String operatorUsername,
		String operatorPassword,
		String operatorDisplayName
) {
}
