package com.platform.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record CatalogAvailabilityRequest(
		@NotNull @Valid List<RuleSpec> rules
) {

	public record RuleSpec(
			@NotNull String subjectKind,
			String role,
			UUID groupId
	) {
	}

}
