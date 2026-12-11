package com.platform.hr;

import java.util.UUID;

public record HrCaseSummary(
		UUID id,
		String number,
		String subject,
		String state,
		String center,
		String serviceName,
		String openedFor
) {
}
