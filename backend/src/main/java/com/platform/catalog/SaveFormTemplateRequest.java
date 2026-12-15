package com.platform.catalog;

import java.util.Map;

public record SaveFormTemplateRequest(
		String name,
		Map<String, String> values
) {
}
