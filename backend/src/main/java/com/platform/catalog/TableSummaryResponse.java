package com.platform.catalog;

import java.util.UUID;

public record TableSummaryResponse(
		UUID id,
		String label,
		String applicationName,
		boolean extendsTask
) {
}
