package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_dictionary_override")
public class DictionaryOverride {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "table_id", nullable = false)
	private UUID tableId;

	@Column(name = "field_name", nullable = false, length = 80)
	private String fieldName;

	@Column(name = "override_label", nullable = false, length = 120)
	private String overrideLabel = "";

	@Column(name = "default_value", nullable = false, length = 255)
	private String defaultValue = "";

	@Column(nullable = false)
	private boolean mandatory;

	@Column(name = "read_only", nullable = false)
	private boolean readOnly;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public UUID getTableId() { return tableId; }
	public void setTableId(UUID tableId) { this.tableId = tableId; }
	public String getFieldName() { return fieldName; }
	public void setFieldName(String fieldName) { this.fieldName = fieldName; }
	public String getOverrideLabel() { return overrideLabel; }
	public void setOverrideLabel(String overrideLabel) { this.overrideLabel = overrideLabel; }
	public String getDefaultValue() { return defaultValue; }
	public void setDefaultValue(String defaultValue) { this.defaultValue = defaultValue; }
	public boolean isMandatory() { return mandatory; }
	public void setMandatory(boolean mandatory) { this.mandatory = mandatory; }
	public boolean isReadOnly() { return readOnly; }
	public void setReadOnly(boolean readOnly) { this.readOnly = readOnly; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
	public Instant getUpdatedAt() { return updatedAt; }
	public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
