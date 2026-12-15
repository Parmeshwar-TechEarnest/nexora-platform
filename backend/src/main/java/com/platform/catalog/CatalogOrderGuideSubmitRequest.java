package com.platform.catalog;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record CatalogOrderGuideSubmitRequest(
		Map<String, String> answers,
		String comment,
		List<UUID> itemIds
) {
}
