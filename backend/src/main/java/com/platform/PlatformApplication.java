package com.platform;

import com.platform.config.EmbeddedDatabase;
import com.platform.config.LiveSecrets;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class PlatformApplication {

	public static void main(String[] args) {
		if (usesExternalDatabase(args)) {
			try {
				LiveSecrets.requireForExternalDatabase();
			} catch (IllegalStateException failure) {
				System.err.println(failure.getMessage());
				System.exit(1);
			}
		} else {
			EmbeddedDatabase.start();
		}
		SpringApplication.run(PlatformApplication.class, args);
	}

	static boolean usesExternalDatabase(String[] args) {
		return requestsExternal(
				System.getProperty("platform.database"),
				System.getenv("PLATFORM_DATABASE"),
				System.getProperty("spring.profiles.active"),
				System.getenv("SPRING_PROFILES_ACTIVE"),
				args
		);
	}

	static boolean requestsExternal(String propertyMode, String environmentMode, String propertyProfiles, String environmentProfiles, String[] args) {
		String mode = first(propertyMode, environmentMode);
		String profiles = first(propertyProfiles, environmentProfiles);
		boolean modeChosen = false;
		if (args != null) {
			for (String arg : args) {
				if (arg.startsWith("--platform.database=")) {
					mode = arg.substring("--platform.database=".length());
					modeChosen = true;
				} else if (arg.startsWith("--spring.profiles.active=")) {
					profiles = arg.substring("--spring.profiles.active=".length());
				}
			}
		}
		if (modeChosen || (mode != null && !mode.isBlank())) {
			return "external".equalsIgnoreCase(mode.trim());
		}
		if (profiles == null) {
			return false;
		}
		for (String profile : profiles.split(",")) {
			if ("live".equalsIgnoreCase(profile.trim())) {
				return true;
			}
		}
		return false;
	}

	private static String first(String preferred, String fallback) {
		if (preferred != null && !preferred.isBlank()) {
			return preferred;
		}
		return fallback;
	}

}
