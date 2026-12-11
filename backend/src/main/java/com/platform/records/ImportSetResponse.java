package com.platform.records;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ImportSetResponse(
		UUID id,
		String name,
		UUID targetTableId,
		String targetLabel,
		List<RowResponse> rows,
		List<ColumnResponse> columns,
		List<ResultResponse> results
) {

	public record RowResponse(UUID id, int position, Map<String, String> values) {
	}

	public record ColumnResponse(String source, String target) {
	}

	public record ResultResponse(UUID rowId, String status, String message, UUID recordId) {
	}

}
