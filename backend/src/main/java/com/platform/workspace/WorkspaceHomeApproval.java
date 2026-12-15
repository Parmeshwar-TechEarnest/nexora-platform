package com.platform.workspace;

import java.time.Instant;
import java.util.UUID;

public record WorkspaceHomeApproval(
		UUID id,
		String flowName,
		UUID tableId,
		UUID recordId,
		Instant askedAt
) {
}
