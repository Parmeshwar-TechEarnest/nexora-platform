package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record CatalogProducerResponse(
		UUID itemId,
		String targetTable,
		List<Mapping> mappings
) {

	public record Mapping(String sourceKind, String sourceValue, String targetField) {
	}

}
