package com.platform.journeys;

import com.platform.updates.UpdateSetResponse;

import java.util.List;
import java.util.UUID;

public record JourneyExportResponse(
		UUID journeyId,
		String journeyName,
		int stepCount,
		UUID updateSetId,
		String updateSetName,
		List<UpdateSetResponse.ChangeResponse> changes
) {
}
