package com.platform.directory;

import java.util.UUID;

public record AssigneeResponse(
		UUID id,
		String displayName,
		String username
) {
}
