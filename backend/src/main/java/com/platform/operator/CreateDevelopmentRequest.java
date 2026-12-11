package com.platform.operator;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateDevelopmentRequest(
		@NotBlank @Size(max = 200) String instanceName,
		@NotBlank @Size(max = 100) String adminUsername,
		@NotBlank @Size(min = 8, max = 100) String adminPassword,
		@NotBlank @Size(max = 200) String adminDisplayName
) {
}
