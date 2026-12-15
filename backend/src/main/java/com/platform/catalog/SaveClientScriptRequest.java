package com.platform.catalog;

public record SaveClientScriptRequest(
		String name,
		String whenType,
		String fieldName,
		String script,
		Boolean active
) {
}
