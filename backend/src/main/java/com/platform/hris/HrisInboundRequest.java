package com.platform.hris;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record HrisInboundRequest(
		@NotBlank String externalId,
		Map<String, String> values
) {
}
