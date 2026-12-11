package com.platform.records;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record GenerateDocumentRequest(@NotNull UUID templateId) {
}
