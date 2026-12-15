package com.platform.catalog;

import com.platform.domain.FieldType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CatalogVariableRequest(
		@Valid List<VariableSpec> variables
) {

	public record VariableSpec(
			@NotBlank @Size(max = 200) String label,
			@NotNull FieldType type,
			boolean required,
			List<String> choices,
			@Size(max = 200) String referenceTable
	) {
	}

}
