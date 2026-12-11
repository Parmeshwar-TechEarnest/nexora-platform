package com.platform.conditions;

import java.util.Set;
import java.util.UUID;

public record ConditionContext(UUID userId, Set<UUID> groupIds) {

	public static ConditionContext empty() {
		return new ConditionContext(null, Set.of());
	}

}
