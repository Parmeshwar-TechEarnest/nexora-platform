package com.platform.esign;

import jakarta.validation.constraints.NotBlank;

public record EsignCallbackRequest(
		@NotBlank String envelopeId,
		String status
) {
}
