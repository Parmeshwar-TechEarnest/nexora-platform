package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogListResponse(
		UUID id,
		String name,
		String applicationCode,
		List<CategoryResponse> categories,
		List<ItemResponse> items
) {

	public CatalogListResponse(UUID id, String name, String applicationCode, List<ItemResponse> items) {
		this(id, name, applicationCode, List.of(), items);
	}

	public record CategoryResponse(
			UUID id,
			String name,
			String detail,
			int position
	) {
	}

	public record ItemResponse(
			UUID id,
			String name,
			String detail,
			String topic,
			UUID categoryId,
			String categoryName,
			List<QuestionResponse> questions,
			List<String> fulfillment
	) {
		public ItemResponse(UUID id, String name, String detail, String topic, List<QuestionResponse> questions, List<String> fulfillment) {
			this(id, name, detail, topic, null, null, questions, fulfillment);
		}
	}

	public record QuestionResponse(
			String label,
			String type,
			boolean required,
			List<String> choices,
			String referenceTable
	) {
		public QuestionResponse(String label, String type, boolean required, List<String> choices) {
			this(label, type, required, choices, null);
		}
	}

}
