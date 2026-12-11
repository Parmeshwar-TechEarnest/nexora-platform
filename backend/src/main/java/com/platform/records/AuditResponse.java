package com.platform.records;

import java.time.Instant;

public record AuditResponse(
		String fieldName,
		String oldValue,
		String newValue,
		Instant createdAt,
		String author,
		String entryKind
) {
}
