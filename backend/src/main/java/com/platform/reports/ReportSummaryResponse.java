package com.platform.reports;

import com.platform.conditions.Condition;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReportSummaryResponse(
		UUID id,
		String name,
		UUID tableId,
		String tableLabel,
		Instant createdAt,
		List<Condition> conditions
) {
}
