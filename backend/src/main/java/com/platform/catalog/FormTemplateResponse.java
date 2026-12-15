package com.platform.catalog;

import java.util.Map;
import java.util.UUID;

public record FormTemplateResponse(
		UUID id,
		String name,
		Map<String, String> values
) {
}
