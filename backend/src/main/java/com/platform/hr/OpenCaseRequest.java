package com.platform.hr;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OpenCaseRequest(
		@NotBlank String serviceCode,
		@NotBlank @Size(max = 200) String subject,
		@NotBlank @Size(max = 4000) String description
) {
}
