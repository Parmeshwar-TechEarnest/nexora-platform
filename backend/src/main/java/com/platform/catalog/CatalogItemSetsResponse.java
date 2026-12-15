package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogItemSetsResponse(
		UUID itemId,
		List<UUID> setIds,
		List<CatalogListResponse.QuestionResponse> variables
) {
}
