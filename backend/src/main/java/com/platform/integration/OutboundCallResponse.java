package com.platform.integration;

import java.time.Instant;
import java.util.UUID;

public record OutboundCallResponse(
		UUID id,
		UUID endpointId,
		String endpointName,
		String address,
		String tableLabel,
		String recordNumber,
		boolean succeeded,
		Integer statusCode,
		String detail,
		Instant calledAt
) {
}
