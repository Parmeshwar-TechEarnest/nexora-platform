package com.platform.esign;

import java.util.Map;
import java.util.UUID;

public record EsignSendResponse(
		UUID letterId,
		String issueStatus,
		String provider,
		String envelopeId,
		Map<String, Object> outbound
) {
}
