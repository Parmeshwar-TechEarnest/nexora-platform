package com.platform.hr;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record HrCaseResponse(
		UUID id,
		String number,
		String subject,
		String description,
		String state,
		String center,
		boolean restricted,
		String serviceName,
		String openedFor,
		String openedBy,
		Instant createdAt,
		List<HrCaseResponse> tasks,
		List<HrNoteResponse> notes
) {
}
