package com.platform.catalog;

import java.util.UUID;

public record ClientScriptResponse(
		UUID id,
		String name,
		String whenType,
		String fieldName,
		String script,
		boolean active
) {
}
