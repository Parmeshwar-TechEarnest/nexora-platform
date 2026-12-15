package com.platform.catalog;

import java.util.List;
import java.util.UUID;

public record ListFilterResponse(
		UUID id,
		String name,
		boolean shared,
		boolean owned,
		boolean canManage,
		List<FilterCondition> conditions
) {
}
