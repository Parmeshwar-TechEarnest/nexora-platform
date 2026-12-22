package com.platform.dashboards;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public final class DashboardRequests {

	private DashboardRequests() {
	}

	public record CreateDashboardRequest(
			@NotBlank String name,
			String description
	) {
	}

	public record AddWidgetRequest(
			@NotBlank String title,
			@NotBlank String widgetType,
			@NotNull UUID tableId,
			String groupByField,
			String filterJson,
			UUID savedFilterId,
			UUID reportId
	) {
	}
}
