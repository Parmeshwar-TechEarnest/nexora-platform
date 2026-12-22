package com.platform.dashboards;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/dashboards")
public class DashboardController {

	private final DashboardService dashboardService;

	public DashboardController(DashboardService dashboardService) {
		this.dashboardService = dashboardService;
	}

	@GetMapping
	public List<DashboardResponses.DashboardResponse> list(Authentication authentication) {
		return dashboardService.list(principal(authentication));
	}

	@GetMapping("/{dashboardId}")
	public DashboardResponses.DashboardResponse get(
			Authentication authentication,
			@PathVariable UUID dashboardId
	) {
		return dashboardService.get(principal(authentication), dashboardId);
	}

	@PostMapping
	public DashboardResponses.DashboardResponse create(
			Authentication authentication,
			@Valid @RequestBody DashboardRequests.CreateDashboardRequest request
	) {
		return dashboardService.create(principal(authentication), request);
	}

	@PostMapping("/{dashboardId}/widgets")
	public DashboardResponses.DashboardResponse addWidget(
			Authentication authentication,
			@PathVariable UUID dashboardId,
			@Valid @RequestBody DashboardRequests.AddWidgetRequest request
	) {
		return dashboardService.addWidget(principal(authentication), dashboardId, request);
	}

	@DeleteMapping("/{dashboardId}/widgets/{widgetId}")
	public DashboardResponses.DashboardResponse deleteWidget(
			Authentication authentication,
			@PathVariable UUID dashboardId,
			@PathVariable UUID widgetId
	) {
		return dashboardService.deleteWidget(principal(authentication), dashboardId, widgetId);
	}

	@GetMapping("/{dashboardId}/widgets/{widgetId}/data")
	public DashboardResponses.WidgetDataResponse runWidget(
			Authentication authentication,
			@PathVariable UUID dashboardId,
			@PathVariable UUID widgetId
	) {
		return dashboardService.runWidget(principal(authentication), dashboardId, widgetId);
	}

	@GetMapping(value = "/{dashboardId}/export.csv", produces = "text/csv")
	public String exportCsv(
			Authentication authentication,
			@PathVariable UUID dashboardId
	) {
		return dashboardService.exportCsv(principal(authentication), dashboardId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}
}
