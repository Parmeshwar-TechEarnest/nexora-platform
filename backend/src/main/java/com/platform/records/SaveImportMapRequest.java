package com.platform.records;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SaveImportMapRequest(
		@NotEmpty @Valid List<ColumnMap> columns
) {

	public record ColumnMap(
			@NotBlank @Size(max = 200) String source,
			@NotBlank @Size(max = 200) String target
	) {
	}

}
