package com.platform.workspace;

import java.time.Instant;
import java.util.UUID;

public record WorkspaceHomeNotice(
		UUID id,
		String subject,
		String body,
		Instant createdAt
) {
}
