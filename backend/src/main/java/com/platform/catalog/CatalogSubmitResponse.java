package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogSubmitResponse(
		UUID requestId,
		String requestNumber,
		List<TaskResponse> fulfillment
) {

	public record TaskResponse(UUID id, String number, String shortDescription) {
	}

}
