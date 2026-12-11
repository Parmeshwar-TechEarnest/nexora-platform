package com.platform.catalog;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record SaveListRequest(
		@NotEmpty List<String> columns,
		String sortField,
		@NotNull String sortDirection,
		String filterField,
		String filterValue
) {
}
