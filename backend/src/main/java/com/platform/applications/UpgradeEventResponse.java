package com.platform.applications;

import java.time.Instant;
import java.util.UUID;

public record UpgradeEventResponse(
		UUID id,
		String applicationCode,
		int fromVersion,
		int toVersion,
		String releaseTrack,
		Instant createdAt
) {
}
