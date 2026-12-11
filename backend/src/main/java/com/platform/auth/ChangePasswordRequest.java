package com.platform.auth;

public record ChangePasswordRequest(String currentPassword, String newPassword) {
}
