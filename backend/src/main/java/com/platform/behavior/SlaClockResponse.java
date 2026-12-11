package com.platform.behavior;

import java.time.Instant;

public record SlaClockResponse(
		String name,
		Instant startedAt,
		Instant pausedAt,
		Instant breachAt,
		Instant breachedAt
) {
}
