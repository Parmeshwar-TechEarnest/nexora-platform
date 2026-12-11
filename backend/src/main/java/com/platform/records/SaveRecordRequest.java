package com.platform.records;

import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record SaveRecordRequest(
		@NotNull Map<String, String> values
) {
}
