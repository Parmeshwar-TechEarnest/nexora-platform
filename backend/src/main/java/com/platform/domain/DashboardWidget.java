package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_dashboard_widget")
public class DashboardWidget {

	@Id
	private UUID id;

	@Column(name = "dashboard_id", nullable = false)
	private UUID dashboardId;

	@Column(nullable = false, length = 120)
	private String title;

	@Column(name = "widget_type", nullable = false, length = 32)
	private String widgetType;

	@Column(name = "table_id", nullable = false)
	private UUID tableId;

	@Column(name = "group_by_field", nullable = false, length = 80)
	private String groupByField = "";

	@Column(name = "filter_json", nullable = false, columnDefinition = "TEXT")
	private String filterJson = "";

	@Column(name = "saved_filter_id")
	private UUID savedFilterId;

	@Column(name = "report_id")
	private UUID reportId;

	@Column(nullable = false)
	private int position;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public UUID getDashboardId() {
		return dashboardId;
	}

	public void setDashboardId(UUID dashboardId) {
		this.dashboardId = dashboardId;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public String getWidgetType() {
		return widgetType;
	}

	public void setWidgetType(String widgetType) {
		this.widgetType = widgetType;
	}

	public UUID getTableId() {
		return tableId;
	}

	public void setTableId(UUID tableId) {
		this.tableId = tableId;
	}

	public String getGroupByField() {
		return groupByField;
	}

	public void setGroupByField(String groupByField) {
		this.groupByField = groupByField;
	}

	public String getFilterJson() {
		return filterJson;
	}

	public void setFilterJson(String filterJson) {
		this.filterJson = filterJson;
	}

	public int getPosition() {
		return position;
	}

	public void setPosition(int position) {
		this.position = position;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

	public UUID getSavedFilterId() {
		return savedFilterId;
	}

	public void setSavedFilterId(UUID savedFilterId) {
		this.savedFilterId = savedFilterId;
	}

	public UUID getReportId() {
		return reportId;
	}

	public void setReportId(UUID reportId) {
		this.reportId = reportId;
	}
}
