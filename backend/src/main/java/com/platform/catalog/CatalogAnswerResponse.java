package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogAnswerResponse(
		UUID requestId,
		UUID itemId,
		List<Answer> variables
) {

	public record Answer(String label, String type, String value) {
	}

}
