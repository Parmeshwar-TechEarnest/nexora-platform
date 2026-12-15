package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogVariableResponse(
		UUID itemId,
		List<CatalogListResponse.QuestionResponse> variables
) {
}
