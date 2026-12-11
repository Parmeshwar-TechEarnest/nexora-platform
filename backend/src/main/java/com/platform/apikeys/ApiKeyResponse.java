package com.platform.apikeys;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiKeyResponse(
		UUID id,
		String name,
		UUID userId,
		String username,
		String displayName,
		String tokenPrefix,
		String token,
		Instant createdAt,
		Instant lastUsedAt,
		Instant revokedAt
) {
}
