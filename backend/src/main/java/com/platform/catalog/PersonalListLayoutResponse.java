package com.platform.catalog;

import java.util.List;
import java.util.Map;

public record PersonalListLayoutResponse(
		boolean personalized,
		List<String> columns,
		Map<String, Integer> widths
) {
}
