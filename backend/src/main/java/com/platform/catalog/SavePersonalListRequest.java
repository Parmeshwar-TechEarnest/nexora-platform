package com.platform.catalog;

import java.util.List;
import java.util.Map;

public record SavePersonalListRequest(
		List<String> columns,
		Map<String, Integer> widths
) {
}
