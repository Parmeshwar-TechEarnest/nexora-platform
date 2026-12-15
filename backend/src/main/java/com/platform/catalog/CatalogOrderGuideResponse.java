package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogOrderGuideResponse(
		UUID id,
		String name,
		String detail,
		UUID sharedSetId,
		String sharedSetName,
		List<CatalogListResponse.QuestionResponse> sharedVariables,
		List<ItemRef> items
) {

	public record ItemRef(UUID id, String name, String catalogName) {
	}

}
