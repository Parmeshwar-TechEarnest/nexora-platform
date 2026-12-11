package com.platform.jobs;

import java.time.Instant;
import java.util.UUID;

public record JobRunResponse(UUID id, String name, Instant ranAt, boolean succeeded, String detail) {
}
