package com.platform.directory;

import java.util.List;
import java.util.UUID;

public record PersonResponse(
		UUID id,
		String username,
		String displayName,
		String email,
		boolean active,
		UUID managerId,
		String managerName,
		List<String> roles,
		List<String> groups
) {
}
