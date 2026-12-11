package com.platform.updates;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddChangeRequest(
		@NotBlank @Size(max = 20) String kind,
		@NotBlank @Size(max = 200) String target,
		@NotBlank String detail
) {
}
