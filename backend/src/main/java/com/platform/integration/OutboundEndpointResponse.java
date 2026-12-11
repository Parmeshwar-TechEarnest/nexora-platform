package com.platform.integration;

import java.util.UUID;

public record OutboundEndpointResponse(UUID id, String name, String address) {
}
