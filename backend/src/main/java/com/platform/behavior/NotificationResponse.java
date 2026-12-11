package com.platform.behavior;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
		UUID id,
		String name,
		String subject,
		String body,
		Instant createdAt,
		Instant emailedAt
) {
}
