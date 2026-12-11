package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogListResponse(
		UUID id,
		String name,
		String applicationCode,
		List<ItemResponse> items
) {

	public record ItemResponse(
			UUID id,
			String name,
			String detail,
			String topic,
			List<QuestionResponse> questions,
			List<String> fulfillment
	) {
	}

	public record QuestionResponse(String label, String type, boolean required, List<String> choices) {
	}

}
