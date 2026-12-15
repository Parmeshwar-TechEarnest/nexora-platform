package com.platform.journeys;

public record JourneyRunStepStateResponse(
		int index,
		String action,
		String label,
		String state
) {
}
