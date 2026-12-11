package com.platform.auth;

public record MfaStatusResponse(boolean enabled, boolean pendingSetup, String secret, String otpAuthUri) {
}
