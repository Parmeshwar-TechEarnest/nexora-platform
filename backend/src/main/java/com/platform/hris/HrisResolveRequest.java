package com.platform.hris;

import jakarta.validation.constraints.NotBlank;

public record HrisResolveRequest(
		@NotBlank String decision
) {
}
