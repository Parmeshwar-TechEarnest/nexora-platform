package com.platform.records;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Map;

public record StageRowsRequest(
		@NotEmpty List<@NotNull Map<String, String>> rows
) {
}
