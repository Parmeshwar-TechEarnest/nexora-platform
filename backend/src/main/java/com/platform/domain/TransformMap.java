package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_transform_map")
public class TransformMap {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(nullable = false, length = 120)
	private String name;

	@Column(name = "target_table_id", nullable = false)
	private UUID targetTableId;

	@Column(name = "coalesce_field", nullable = false, length = 80)
	private String coalesceField = "";

	@Column(name = "field_mappings_json", nullable = false, columnDefinition = "TEXT")
	private String fieldMappingsJson = "{}";

	@Column(name = "on_before_script", nullable = false, columnDefinition = "TEXT")
	private String onBeforeScript = "";

	@Column(name = "schedule_cron", nullable = false, length = 64)
	private String scheduleCron = "";

	@Column(nullable = false)
	private boolean active = true;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public String getName() { return name; }
	public void setName(String name) { this.name = name; }
	public UUID getTargetTableId() { return targetTableId; }
	public void setTargetTableId(UUID targetTableId) { this.targetTableId = targetTableId; }
	public String getCoalesceField() { return coalesceField; }
	public void setCoalesceField(String coalesceField) { this.coalesceField = coalesceField; }
	public String getFieldMappingsJson() { return fieldMappingsJson; }
	public void setFieldMappingsJson(String fieldMappingsJson) { this.fieldMappingsJson = fieldMappingsJson; }
	public String getOnBeforeScript() { return onBeforeScript; }
	public void setOnBeforeScript(String onBeforeScript) { this.onBeforeScript = onBeforeScript; }
	public String getScheduleCron() { return scheduleCron; }
	public void setScheduleCron(String scheduleCron) { this.scheduleCron = scheduleCron; }
	public boolean isActive() { return active; }
	public void setActive(boolean active) { this.active = active; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
