package com.platform.hr;

import jakarta.validation.constraints.NotBlank;

public record StartOnboardingRequest(@NotBlank String username) {
}
