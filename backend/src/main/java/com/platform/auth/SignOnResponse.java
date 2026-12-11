package com.platform.auth;

public record SignOnResponse(boolean enabled, String address, String secret) {
}
