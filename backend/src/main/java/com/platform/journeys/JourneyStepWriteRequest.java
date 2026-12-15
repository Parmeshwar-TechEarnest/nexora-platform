package com.platform.journeys;

import java.util.List;

public record JourneyStepWriteRequest(
		String action,
		String approverField,
		String taskTable,
		String shortDescription,
		String assignmentGroup,
		String notification,
		String recipientField,
		String matchField,
		String matchFrom,
		String whenField,
		String whenValue,
		Boolean createIfMissing,
		Boolean updateExisting,
		List<JourneyAssignmentResponse> assignments
) {
}
