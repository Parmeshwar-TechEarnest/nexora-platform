package com.platform.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CatalogProducerRequest(
		@NotBlank @Size(max = 200) String targetTable,
		@Valid List<MappingSpec> mappings
) {

	public record MappingSpec(
			@NotBlank @Size(max = 40) String sourceKind,
			@Size(max = 500) String sourceValue,
			@NotBlank @Size(max = 100) String targetField
	) {
	}

}
