package com.platform.directory;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record SavePersonRequest(
		@NotBlank @Size(max = 200) String displayName,
		@NotBlank @Email @Size(max = 200) String email,
		@NotBlank @Size(max = 100) String username,
		@Size(min = 8, max = 100, message = "Enter a password of at least 8 characters") String password,
		boolean active,
		UUID managerId,
		@NotEmpty(message = "Choose at least one role") List<String> roles
) {
}
