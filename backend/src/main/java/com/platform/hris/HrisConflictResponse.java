package com.platform.hris;

import java.util.UUID;

public record HrisConflictResponse(
		UUID id,
		UUID connectorId,
		String externalId,
		String field,
		String incomingValue,
		String currentValue,
		String status,
		String shortDescription
) {
}
