package com.platform.catalog;

import java.util.Map;

public record CatalogSubmitRequest(
		Map<String, String> answers,
		String comment
) {
}
