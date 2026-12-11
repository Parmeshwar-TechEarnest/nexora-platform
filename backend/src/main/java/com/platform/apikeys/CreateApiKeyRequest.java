package com.platform.apikeys;

import java.util.UUID;

public record CreateApiKeyRequest(String name, UUID userId) {
}
