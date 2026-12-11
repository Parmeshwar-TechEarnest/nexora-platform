package com.platform.updates;

import java.util.List;
import java.util.UUID;

public record UpdateSetResponse(
		UUID id,
		String name,
		String sourceInstance,
		List<ChangeResponse> changes
) {

	public record ChangeResponse(String kind, String target) {
	}

}
