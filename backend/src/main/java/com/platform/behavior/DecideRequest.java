package com.platform.behavior;

import jakarta.validation.constraints.NotBlank;

public record DecideRequest(@NotBlank String decision) {
}
