package com.platform.journeys;

import java.time.Instant;
import java.util.UUID;

public record JourneyRunSummaryResponse(
		UUID id,
		UUID recordId,
		String recordLabel,
		String status,
		int nextStep,
		Instant startedAt
) {
}
