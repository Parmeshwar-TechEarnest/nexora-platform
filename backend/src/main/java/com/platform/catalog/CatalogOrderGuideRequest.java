package com.platform.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record CatalogOrderGuideRequest(
		UUID id,
		@NotBlank @Size(max = 200) String name,
		@Size(max = 2000) String detail,
		UUID sharedSetId,
		List<UUID> itemIds
) {
}
