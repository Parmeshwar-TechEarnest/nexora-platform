package com.platform.records;

import java.util.List;

public record BulkListActionResponse(
		String action,
		int updated,
		int failed,
		List<String> errors,
		List<RecordResponse> records
) {
}
