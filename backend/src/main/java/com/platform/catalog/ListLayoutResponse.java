package com.platform.catalog;

import java.util.List;

public record ListLayoutResponse(
		List<String> columns,
		String sortField,
		String sortDirection,
		String filterField,
		String filterValue
) {
}
