package com.platform.hris;

import java.util.List;
import java.util.Map;

public record HrisAdapterResponse(
		String code,
		List<String> authFields,
		Map<String, Object> samplePayload
) {
}
