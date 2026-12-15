package com.platform.journeys;

import java.util.List;
import java.util.UUID;

public record JourneyResponse(
		UUID id,
		String name,
		String detail,
		String table,
		String when,
		String conditionField,
		String conditionValue,
		String applicationCode,
		List<JourneyStepResponse> steps
) {
}
