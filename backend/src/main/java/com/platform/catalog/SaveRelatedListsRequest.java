package com.platform.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record SaveRelatedListsRequest(
		@NotNull List<@Valid RelatedRequest> lists
) {

	public record RelatedRequest(
			@NotNull String label,
			@NotNull UUID relatedTableId,
			@NotNull String referenceField
	) {
	}

}
