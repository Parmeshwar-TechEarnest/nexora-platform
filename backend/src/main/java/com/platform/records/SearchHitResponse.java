package com.platform.records;

import java.util.UUID;

public record SearchHitResponse(
		String kind,
		UUID tableId,
		String tableLabel,
		UUID recordId,
		String number,
		String shortDescription,
		String href
) {
}
