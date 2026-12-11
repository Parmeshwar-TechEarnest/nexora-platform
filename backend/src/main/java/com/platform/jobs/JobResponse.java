package com.platform.jobs;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record JobResponse(
		UUID id,
		String name,
		String scheduleKind,
		int hour,
		int minute,
		Integer everyMinutes,
		String action,
		String actionDetail,
		Instant lastRanAt,
		Boolean lastSucceeded,
		long failedRunCount,
		List<JobRunResponse> runs
) {
}
