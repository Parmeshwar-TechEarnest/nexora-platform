package com.platform.behavior;

import java.time.Instant;
import java.util.UUID;

public record ApprovalResponse(
		UUID id,
		String flowName,
		UUID tableId,
		UUID recordId,
		String username,
		String decision,
		Instant askedAt,
		Instant decidedAt
) {
}
