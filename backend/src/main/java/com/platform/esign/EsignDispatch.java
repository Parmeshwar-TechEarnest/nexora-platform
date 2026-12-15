package com.platform.esign;

import java.util.Map;

public record EsignDispatch(
		EsignEnvelope envelope,
		Map<String, Object> outbound
) {
}
