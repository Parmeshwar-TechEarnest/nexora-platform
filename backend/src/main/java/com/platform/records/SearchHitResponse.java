package com.platform.records;

import java.util.UUID;

public record SearchHitResponse(
		UUID tableId,
		String tableLabel,
		UUID recordId,
		String number,
		String shortDescription
) {
}
