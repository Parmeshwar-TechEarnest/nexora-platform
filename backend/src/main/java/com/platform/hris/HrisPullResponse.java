package com.platform.hris;

import java.util.UUID;

public record HrisPullResponse(
		UUID syncRunId,
		String status,
		int created,
		int updated,
		int conflicts,
		String detail
) {
}
