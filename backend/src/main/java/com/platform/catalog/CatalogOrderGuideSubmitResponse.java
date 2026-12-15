package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogOrderGuideSubmitResponse(
		UUID guideId,
		List<Entry> requests
) {

	public record Entry(UUID itemId, String itemName, CatalogSubmitResponse result) {
	}

}
