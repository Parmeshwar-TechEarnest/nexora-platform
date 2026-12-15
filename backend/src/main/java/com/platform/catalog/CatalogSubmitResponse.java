package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogSubmitResponse(
		UUID requestId,
		String requestNumber,
		List<TaskResponse> fulfillment,
		ProducedRecord produced
) {

	public CatalogSubmitResponse(UUID requestId, String requestNumber, List<TaskResponse> fulfillment) {
		this(requestId, requestNumber, fulfillment, null);
	}

	public record TaskResponse(UUID id, String number, String shortDescription) {
	}

	public record ProducedRecord(UUID tableId, String tableLabel, UUID recordId, String number) {
	}

}
