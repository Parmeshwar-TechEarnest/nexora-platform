package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogVariableSetResponse(
		UUID id,
		String name,
		List<CatalogListResponse.QuestionResponse> variables
) {
}
