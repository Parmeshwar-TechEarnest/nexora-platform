package com.platform.hr;

import java.time.Instant;
import java.util.UUID;

public record HrNoteResponse(
		UUID id,
		String kind,
		String body,
		String author,
		Instant createdAt
) {
}
