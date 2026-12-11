package com.platform.health;

public record HealthResponse(String status, long failedRequests) {
}
