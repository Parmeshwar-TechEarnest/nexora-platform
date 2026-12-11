package com.platform.health;

import com.platform.observability.RequestMetrics;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class HealthController {

	private final RequestMetrics metrics;

	public HealthController(RequestMetrics metrics) {
		this.metrics = metrics;
	}

	@GetMapping
	public HealthResponse health() {
		return new HealthResponse("up", metrics.failedRequests());
	}

}
