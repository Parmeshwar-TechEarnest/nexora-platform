package com.platform.records;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateImportSetRequest(
		@NotBlank @Size(max = 200) String name,
		@NotNull UUID targetTableId
) {
}
