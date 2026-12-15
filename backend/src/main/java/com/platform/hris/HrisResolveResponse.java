package com.platform.hris;

import java.util.UUID;

public record HrisResolveResponse(
		UUID conflictId,
		String decision,
		String status,
		String detail
) {
}
