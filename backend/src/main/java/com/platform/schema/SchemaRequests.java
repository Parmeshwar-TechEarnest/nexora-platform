package com.platform.schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public final class SchemaRequests {

	private SchemaRequests() {
	}

	public record SaveOverrideRequest(
			@NotNull UUID tableId,
			@NotBlank String fieldName,
			String overrideLabel,
			String defaultValue,
			boolean mandatory,
			boolean readOnly
	) {
	}

	public record SaveDependencyRequest(
			@NotNull UUID tableId,
			@NotBlank String controllerField,
			@NotBlank String controllerValue,
			@NotBlank String dependentField,
			String allowedValues
	) {
	}
}
