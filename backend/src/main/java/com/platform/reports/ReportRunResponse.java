package com.platform.reports;

import com.platform.conditions.Condition;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReportRunResponse(
		UUID id,
		String name,
		UUID tableId,
		String tableLabel,
		Instant createdAt,
		long count,
		Instant ranAt,
		List<Condition> conditions
) {
}
