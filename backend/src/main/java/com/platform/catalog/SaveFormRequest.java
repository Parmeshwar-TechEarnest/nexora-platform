package com.platform.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record SaveFormRequest(
		@NotEmpty List<@Valid SectionRequest> sections
) {

	public record SectionRequest(
			@NotNull String name,
			@NotNull List<String> fields
	) {
	}

}
