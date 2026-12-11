package com.platform.observability;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

@Component
public class RequestMetrics {

	private final AtomicLong requestCount = new AtomicLong();
	private final AtomicLong failedRequests = new AtomicLong();
	private final AtomicLong totalDurationMs = new AtomicLong();
	private final AtomicLong maxDurationMs = new AtomicLong();

	public void record(int status, long durationMs) {
		long safeDuration = Math.max(0L, durationMs);
		requestCount.incrementAndGet();
		totalDurationMs.addAndGet(safeDuration);
		maxDurationMs.accumulateAndGet(safeDuration, Math::max);
		if (status >= 400) {
			failedRequests.incrementAndGet();
		}
	}

	public long failedRequests() {
		return failedRequests.get();
	}

	public RequestMetricsSnapshot snapshot() {
		long count = requestCount.get();
		long total = totalDurationMs.get();
		long average = count == 0L ? 0L : total / count;
		return new RequestMetricsSnapshot(count, failedRequests.get(), average, maxDurationMs.get());
	}

}
