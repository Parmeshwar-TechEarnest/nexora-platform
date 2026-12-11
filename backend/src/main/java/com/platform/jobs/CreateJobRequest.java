package com.platform.jobs;

public record CreateJobRequest(
		String name,
		String scheduleKind,
		Integer hour,
		Integer minute,
		Integer everyMinutes,
		String action,
		String actionDetail
) {
}
