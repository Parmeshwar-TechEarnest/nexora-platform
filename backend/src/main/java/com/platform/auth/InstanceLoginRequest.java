package com.platform.auth;

import jakarta.validation.constraints.NotBlank;

public record InstanceLoginRequest(
		@NotBlank String instanceSlug,
		@NotBlank String username,
		@NotBlank String password
) {
}
