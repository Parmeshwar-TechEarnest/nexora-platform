package com.platform.hr;

import jakarta.validation.constraints.NotBlank;

public record UpdateCaseRequest(@NotBlank String state) {
}
