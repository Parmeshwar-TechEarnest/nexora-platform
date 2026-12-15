package com.platform.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record CatalogVariableSetRequest(
		UUID id,
		@NotBlank @Size(max = 200) String name,
		@Valid List<CatalogVariableRequest.VariableSpec> variables
) {
}
