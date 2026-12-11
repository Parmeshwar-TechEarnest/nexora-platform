package com.platform.operator;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateInstanceRequest(
		@NotBlank @Size(max = 200) String clientName,
		@NotBlank @Size(max = 200) String instanceName,
		@NotBlank @Size(max = 100) String adminUsername,
		@NotBlank @Size(min = 8, max = 100) String adminPassword,
		@NotBlank @Size(max = 200) String adminDisplayName,
		@NotEmpty(message = "Choose at least one product") List<String> products,
		Boolean dedicatedDatabase
) {
}
