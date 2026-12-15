package com.platform.records;

import java.util.List;
import java.util.UUID;

public record BulkListActionRequest(
		String action,
		List<UUID> recordIds,
		String assignedTo,
		String tagName
) {
}
