package com.platform.updates;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateUpdateSetRequest(
		@NotBlank @Size(max = 200) String name
) {
}
