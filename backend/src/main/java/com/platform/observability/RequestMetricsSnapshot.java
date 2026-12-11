package com.platform.observability;

public record RequestMetricsSnapshot(
		long requestCount,
		long failedRequests,
		long averageDurationMs,
		long maxDurationMs
) {
}
