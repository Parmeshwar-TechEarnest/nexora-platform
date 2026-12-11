package com.platform.catalog;

import java.util.List;

public record SaveUiPolicyRequest(
		String whenField,
		String whenValue,
		List<UiPolicyCondition> conditions,
		String thenField,
		String effect
) {
}
