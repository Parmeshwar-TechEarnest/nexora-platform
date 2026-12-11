package com.platform.hris;

import java.util.UUID;

public record HrisInboundResponse(
		UUID personId,
		String username,
		String action,
		int conflictCount
) {
}
