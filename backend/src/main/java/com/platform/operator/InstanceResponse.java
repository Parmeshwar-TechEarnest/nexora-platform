package com.platform.operator;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InstanceResponse(
		UUID id,
		String clientName,
		String instanceName,
		String slug,
		String adminUsername,
		List<String> products,
		Instant createdAt,
		String environment,
		Integer peopleLimit,
		Integer requestsPerMinute,
		Integer storageLimitMb,
		boolean ssoEnabled,
		String databaseName,
		String releaseTrack
) {
}
