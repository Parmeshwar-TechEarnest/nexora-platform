package com.platform.properties;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SavePropertyRequest(
		@NotBlank @Size(max = 80) String name,
		@NotBlank @Size(max = 1000) String value,
		@Size(max = 300) String description
) {
}
