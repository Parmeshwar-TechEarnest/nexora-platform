package com.platform;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiveDatabaseTest {

	@Test
	void aLiveProfileDoesNotStartTheTemporaryDatabase() {
		assertTrue(decide(null, null, null, null, "--spring.profiles.active=live"));
		assertTrue(decide("external", null, null, null));
		assertTrue(decide(null, "external", null, null));
		assertTrue(decide(null, null, "default,live", null));
	}

	@Test
	void aDeveloperRunStillUsesTheTemporaryDatabase() {
		assertFalse(decide(null, null, null, null));
		assertFalse(decide("embedded", null, "live", null));
		assertFalse(decide(null, null, "default", null, "--platform.database=embedded"));
	}

	private boolean decide(String propertyMode, String environmentMode, String propertyProfiles, String environmentProfiles, String... args) {
		return PlatformApplication.requestsExternal(propertyMode, environmentMode, propertyProfiles, environmentProfiles, args);
	}

}
