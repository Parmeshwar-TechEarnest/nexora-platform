package com.platform.records;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record RecordTagMapResponse(
		List<RecordTagResponse> tags,
		Map<UUID, List<RecordTagResponse>> byRecord
) {
}
