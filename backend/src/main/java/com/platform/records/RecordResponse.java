package com.platform.records;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record RecordResponse(
		UUID id,
		Map<String, String> values,
		Instant createdAt,
		Instant updatedAt,
		UUID createdBy,
		UUID updatedBy,
		int updateCount,
		boolean active,
		boolean workNotesVisible
) {
}
