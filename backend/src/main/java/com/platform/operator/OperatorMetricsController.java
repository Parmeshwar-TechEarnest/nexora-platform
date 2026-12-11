package com.platform.operator;

import com.platform.observability.RequestMetrics;
import com.platform.observability.RequestMetricsSnapshot;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/operator")
public class OperatorMetricsController {

	private final OperatorAuthService authService;
	private final RequestMetrics metrics;

	public OperatorMetricsController(OperatorAuthService authService, RequestMetrics metrics) {
		this.authService = authService;
		this.metrics = metrics;
	}

	@GetMapping("/metrics")
	public RequestMetricsSnapshot metrics() {
		authService.current();
		return metrics.snapshot();
	}

}
