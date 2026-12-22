package com.platform.dashboards;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.domain.Dashboard;
import com.platform.domain.DashboardRepository;
import com.platform.domain.DashboardWidget;
import com.platform.domain.DashboardWidgetRepository;
import com.platform.domain.DataTable;
import com.platform.domain.SavedListFilterRepository;
import com.platform.domain.SavedReportRepository;
import com.platform.conditions.Condition;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class DashboardService {

	private static final Set<String> WIDGET_TYPES = Set.of("LIST", "COUNT", "CHART");

	private final DashboardRepository dashboards;
	private final DashboardWidgetRepository widgets;
	private final CatalogService catalogService;
	private final RecordService recordService;
	private final SavedReportRepository savedReports;
	private final SavedListFilterRepository savedFilters;
	private final ObjectMapper json;

	public DashboardService(
			DashboardRepository dashboards,
			DashboardWidgetRepository widgets,
			CatalogService catalogService,
			RecordService recordService,
			SavedReportRepository savedReports,
			SavedListFilterRepository savedFilters,
			ObjectMapper json
	) {
		this.dashboards = dashboards;
		this.widgets = widgets;
		this.catalogService = catalogService;
		this.recordService = recordService;
		this.savedReports = savedReports;
		this.savedFilters = savedFilters;
		this.json = json;
	}

	@Transactional(readOnly = true)
	public List<DashboardResponses.DashboardResponse> list(PlatformPrincipal principal) {
		return dashboards.findByInstanceIdOrderByUpdatedAtDesc(principal.getInstanceId()).stream()
				.map(this::toResponse)
				.toList();
	}

	@Transactional(readOnly = true)
	public DashboardResponses.DashboardResponse get(PlatformPrincipal principal, UUID dashboardId) {
		Dashboard dashboard = requireDashboard(principal, dashboardId);
		return toResponse(dashboard);
	}

	@Transactional
	public DashboardResponses.DashboardResponse create(
			PlatformPrincipal principal,
			DashboardRequests.CreateDashboardRequest request
	) {
		requireAdmin(principal);
		Instant now = Instant.now();
		Dashboard dashboard = new Dashboard();
		dashboard.setId(UUID.randomUUID());
		dashboard.setInstanceId(principal.getInstanceId());
		dashboard.setName(request.name().trim());
		dashboard.setDescription(request.description() == null ? "" : request.description().trim());
		dashboard.setCreatedBy(principal.getUserId());
		dashboard.setCreatedAt(now);
		dashboard.setUpdatedAt(now);
		dashboards.save(dashboard);
		return toResponse(dashboard);
	}

	@Transactional
	public DashboardResponses.DashboardResponse addWidget(
			PlatformPrincipal principal,
			UUID dashboardId,
			DashboardRequests.AddWidgetRequest request
	) {
		requireAdmin(principal);
		Dashboard dashboard = requireDashboard(principal, dashboardId);
		String type = request.widgetType().trim().toUpperCase(Locale.ROOT);
		if (!WIDGET_TYPES.contains(type)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Widget type must be LIST, COUNT, or CHART");
		}
		catalogService.requireReadable(principal, request.tableId());
		List<DashboardWidget> existing = widgets.findByDashboardIdOrderByPositionAscCreatedAtAsc(dashboardId);
		DashboardWidget widget = new DashboardWidget();
		widget.setId(UUID.randomUUID());
		widget.setDashboardId(dashboardId);
		widget.setTitle(request.title().trim());
		widget.setWidgetType(type);
		widget.setTableId(request.tableId());
		widget.setGroupByField(request.groupByField() == null ? "" : request.groupByField().trim());
		widget.setFilterJson(request.filterJson() == null ? "" : request.filterJson().trim());
		widget.setSavedFilterId(request.savedFilterId());
		widget.setReportId(request.reportId());
		widget.setPosition(existing.size());
		widget.setCreatedAt(Instant.now());
		widgets.save(widget);

		dashboard.setUpdatedAt(Instant.now());
		dashboards.save(dashboard);
		return toResponse(dashboard);
	}

	@Transactional
	public DashboardResponses.DashboardResponse deleteWidget(
			PlatformPrincipal principal,
			UUID dashboardId,
			UUID widgetId
	) {
		requireAdmin(principal);
		Dashboard dashboard = requireDashboard(principal, dashboardId);
		DashboardWidget widget = widgets.findByIdAndDashboardId(widgetId, dashboardId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Widget not found"));
		widgets.delete(widget);
		dashboard.setUpdatedAt(Instant.now());
		dashboards.save(dashboard);
		return toResponse(dashboard);
	}

	@Transactional(readOnly = true)
	public DashboardResponses.WidgetDataResponse runWidget(
			PlatformPrincipal principal,
			UUID dashboardId,
			UUID widgetId
	) {
		requireDashboard(principal, dashboardId);
		DashboardWidget widget = widgets.findByIdAndDashboardId(widgetId, dashboardId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Widget not found"));
		DataTable table = catalogService.requireReadable(principal, widget.getTableId());
		List<Condition> conditions = resolveConditions(principal, widget);
		List<RecordResponse> records = recordService.list(principal, table.getId(), conditions);
		long count = records.size();

		if ("COUNT".equals(widget.getWidgetType())) {
			return new DashboardResponses.WidgetDataResponse(widgetId, widget.getWidgetType(), count, List.of(), List.of());
		}

		if ("CHART".equals(widget.getWidgetType())) {
			String groupField = widget.getGroupByField().isBlank() ? "state" : widget.getGroupByField();
			Map<String, Long> grouped = new LinkedHashMap<>();
			for (RecordResponse row : records) {
				String val = row.values().get(groupField);
				String label = val == null || val.isBlank() ? "(empty)" : val;
				grouped.merge(label, 1L, Long::sum);
			}
			List<DashboardResponses.ChartBucket> buckets = grouped.entrySet().stream()
					.map(e -> new DashboardResponses.ChartBucket(e.getKey(), e.getValue()))
					.toList();
			return new DashboardResponses.WidgetDataResponse(widgetId, widget.getWidgetType(), count, buckets, List.of());
		}

		List<Map<String, Object>> rows = new ArrayList<>();
		for (RecordResponse row : records.stream().limit(25).toList()) {
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("id", row.id());
			item.put("number", row.values().getOrDefault("number", ""));
			item.putAll(row.values());
			rows.add(item);
		}
		return new DashboardResponses.WidgetDataResponse(widgetId, widget.getWidgetType(), count, List.of(), rows);
	}

	@Transactional(readOnly = true)
	public String exportCsv(PlatformPrincipal principal, UUID dashboardId) {
		Dashboard dashboard = requireDashboard(principal, dashboardId);
		StringBuilder csv = new StringBuilder("Dashboard,Widget,Type,Metric,Value\n");
		for (DashboardWidget widget : widgets.findByDashboardIdOrderByPositionAscCreatedAtAsc(dashboardId)) {
			DashboardResponses.WidgetDataResponse data = runWidget(principal, dashboardId, widget.getId());
			if ("CHART".equals(widget.getWidgetType()) && !data.buckets().isEmpty()) {
				for (DashboardResponses.ChartBucket bucket : data.buckets()) {
					csv.append(csvCell(dashboard.getName())).append(',')
							.append(csvCell(widget.getTitle())).append(',')
							.append(csvCell(widget.getWidgetType())).append(',')
							.append(csvCell(bucket.label())).append(',')
							.append(bucket.count()).append('\n');
				}
			} else {
				csv.append(csvCell(dashboard.getName())).append(',')
						.append(csvCell(widget.getTitle())).append(',')
						.append(csvCell(widget.getWidgetType())).append(',')
						.append("total,")
						.append(data.count()).append('\n');
			}
		}
		return csv.toString();
	}

	private String csvCell(String value) {
		if (value == null) {
			return "\"\"";
		}
		return "\"" + value.replace("\"", "\"\"") + "\"";
	}

	private Dashboard requireDashboard(PlatformPrincipal principal, UUID dashboardId) {
		return dashboards.findByIdAndInstanceId(dashboardId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dashboard not found"));
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!"ADMIN".equalsIgnoreCase(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
		}
	}

	private DashboardResponses.DashboardResponse toResponse(Dashboard dashboard) {
		List<DashboardResponses.WidgetResponse> widgetRows = widgets
				.findByDashboardIdOrderByPositionAscCreatedAtAsc(dashboard.getId())
				.stream()
				.map(w -> new DashboardResponses.WidgetResponse(
						w.getId(),
						w.getTitle(),
						w.getWidgetType(),
						w.getTableId(),
						w.getGroupByField(),
						w.getFilterJson(),
						w.getSavedFilterId(),
						w.getReportId(),
						w.getPosition()
				))
				.toList();
		return new DashboardResponses.DashboardResponse(
				dashboard.getId(),
				dashboard.getName(),
				dashboard.getDescription(),
				dashboard.getCreatedAt(),
				dashboard.getUpdatedAt(),
				widgetRows
		);
	}

	private List<Condition> resolveConditions(PlatformPrincipal principal, DashboardWidget widget) {
		String raw = widget.getFilterJson();
		if (widget.getReportId() != null) {
			raw = savedReports.findByIdAndInstanceId(widget.getReportId(), principal.getInstanceId())
					.map(r -> r.getConditionsJson())
					.orElse(raw);
		} else if (widget.getSavedFilterId() != null) {
			raw = savedFilters.findById(widget.getSavedFilterId())
					.map(f -> f.getConditions())
					.orElse(raw);
		}
		if (raw == null || raw.isBlank()) {
			return List.of();
		}
		try {
			return json.readValue(raw, new TypeReference<List<Condition>>() {});
		} catch (RuntimeException ignored) {
			return List.of();
		}
	}
}
