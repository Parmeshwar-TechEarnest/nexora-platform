package com.platform.catalog;

import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record CatalogItemMetaRequest(
		@NotBlank String name,
		String detail,
		String topic,
		UUID categoryId
) {
}
