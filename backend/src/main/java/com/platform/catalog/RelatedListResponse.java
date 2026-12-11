package com.platform.catalog;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record RelatedListResponse(
		String label,
		UUID relatedTableId,
		String relatedTableLabel,
		String referenceField
) {
}

record RelatedRecordsResponse(
		String label,
		UUID tableId,
		List<ColumnResponse> columns,
		List<RowResponse> records
) {

	record ColumnResponse(String name, String label) {
	}

	record RowResponse(UUID id, Map<String, String> values) {
	}

}
