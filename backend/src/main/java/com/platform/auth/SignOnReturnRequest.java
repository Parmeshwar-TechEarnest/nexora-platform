package com.platform.auth;

public record SignOnReturnRequest(String instance, String username, Long expires, String proof) {
}
