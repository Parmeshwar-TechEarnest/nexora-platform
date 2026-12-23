package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_event_registry")
public class EventRegistryEntry {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "event_name", nullable = false, length = 120)
	private String eventName;

	@Column(name = "table_name", nullable = false, length = 80)
	private String tableName = "";

	@Column(nullable = false, columnDefinition = "TEXT")
	private String description = "";

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public String getEventName() { return eventName; }
	public void setEventName(String eventName) { this.eventName = eventName; }
	public String getTableName() { return tableName; }
	public void setTableName(String tableName) { this.tableName = tableName; }
	public String getDescription() { return description; }
	public void setDescription(String description) { this.description = description; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
