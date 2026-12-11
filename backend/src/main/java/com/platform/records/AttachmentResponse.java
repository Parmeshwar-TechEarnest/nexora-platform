package com.platform.records;

import java.time.Instant;
import java.util.UUID;

public record AttachmentResponse(
		UUID id,
		String fileName,
		String contentType,
		int byteSize,
		Instant createdAt
) {
}
