package com.platform.records;

import java.util.UUID;

public record RecordTagResponse(UUID id, String name, long usageCount) {
}
