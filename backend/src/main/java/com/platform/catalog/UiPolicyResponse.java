package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record UiPolicyResponse(
		UUID id,
		String whenField,
		String whenValue,
		List<UiPolicyCondition> conditions,
		String thenField,
		String effect
) {
}
