package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_field_dependency")
public class FieldDependency {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "table_id", nullable = false)
	private UUID tableId;

	@Column(name = "controller_field", nullable = false, length = 80)
	private String controllerField;

	@Column(name = "controller_value", nullable = false, length = 120)
	private String controllerValue;

	@Column(name = "dependent_field", nullable = false, length = 80)
	private String dependentField;

	@Column(name = "allowed_values", nullable = false, columnDefinition = "TEXT")
	private String allowedValues = "";

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public UUID getTableId() { return tableId; }
	public void setTableId(UUID tableId) { this.tableId = tableId; }
	public String getControllerField() { return controllerField; }
	public void setControllerField(String controllerField) { this.controllerField = controllerField; }
	public String getControllerValue() { return controllerValue; }
	public void setControllerValue(String controllerValue) { this.controllerValue = controllerValue; }
	public String getDependentField() { return dependentField; }
	public void setDependentField(String dependentField) { this.dependentField = dependentField; }
	public String getAllowedValues() { return allowedValues; }
	public void setAllowedValues(String allowedValues) { this.allowedValues = allowedValues; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
