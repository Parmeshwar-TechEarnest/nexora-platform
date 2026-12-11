package com.platform.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record AddFieldsRequest(
		@NotEmpty @Valid List<CreateTableRequest.FieldRequest> fields
) {
}
