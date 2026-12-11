package com.platform.directory;

import java.util.List;
import java.util.UUID;

public record GroupDetailResponse(
		UUID id,
		String name,
		List<String> members,
		List<String> roles
) {
}
