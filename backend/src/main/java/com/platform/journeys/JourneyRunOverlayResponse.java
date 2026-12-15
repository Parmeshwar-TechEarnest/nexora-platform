package com.platform.journeys;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record JourneyRunOverlayResponse(
		UUID id,
		UUID journeyId,
		String journeyName,
		UUID recordId,
		String recordLabel,
		String status,
		int nextStep,
		Instant startedAt,
		List<JourneyRunStepStateResponse> steps
) {
}
