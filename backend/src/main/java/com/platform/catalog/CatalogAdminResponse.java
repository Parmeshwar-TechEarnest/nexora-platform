package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogAdminResponse(
		List<CatalogAdmin> catalogs
) {

	public record CatalogAdmin(
			UUID id,
			String name,
			String applicationCode,
			List<CatalogListResponse.CategoryResponse> categories,
			List<ItemAdmin> items
	) {
	}

	public record ItemAdmin(
			UUID id,
			String name,
			String detail,
			String topic,
			UUID categoryId,
			String categoryName,
			List<AvailabilityRule> availability
	) {
	}

	public record AvailabilityRule(
			String subjectKind,
			String role,
			UUID groupId,
			String groupName
	) {
	}

}
