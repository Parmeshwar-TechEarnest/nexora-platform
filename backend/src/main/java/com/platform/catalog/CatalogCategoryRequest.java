package com.platform.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record CatalogCategoryRequest(
		@NotNull @Valid List<CategorySpec> categories
) {

	public record CategorySpec(
			UUID id,
			@NotNull String name,
			String detail,
			Integer position
	) {
	}

}
