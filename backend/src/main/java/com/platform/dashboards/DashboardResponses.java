package com.platform.dashboards;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class DashboardResponses {

	private DashboardResponses() {
	}

	public record DashboardResponse(
			UUID id,
			String name,
			String description,
			Instant createdAt,
			Instant updatedAt,
			List<WidgetResponse> widgets
	) {
	}

	public record WidgetResponse(
			UUID id,
			String title,
			String widgetType,
			UUID tableId,
			String groupByField,
			String filterJson,
			UUID savedFilterId,
			UUID reportId,
			int position
	) {
	}

	public record WidgetDataResponse(
			UUID widgetId,
			String widgetType,
			long count,
			List<ChartBucket> buckets,
			List<Map<String, Object>> rows
	) {
	}

	public record ChartBucket(String label, long count) {
	}
}
