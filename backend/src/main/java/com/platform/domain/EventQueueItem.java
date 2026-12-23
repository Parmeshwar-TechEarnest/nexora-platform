package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_event_queue")
public class EventQueueItem {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "event_name", nullable = false, length = 120)
	private String eventName;

	@Column(name = "table_name", nullable = false, length = 80)
	private String tableName = "";

	@Column(name = "record_id")
	private UUID recordId;

	@Column(nullable = false, length = 255)
	private String parm1 = "";

	@Column(nullable = false, length = 255)
	private String parm2 = "";

	@Column(nullable = false, length = 24)
	private String state = "READY";

	@Column(name = "processed_at")
	private Instant processedAt;

	@Column(name = "error_message", nullable = false, columnDefinition = "TEXT")
	private String errorMessage = "";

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
	public UUID getRecordId() { return recordId; }
	public void setRecordId(UUID recordId) { this.recordId = recordId; }
	public String getParm1() { return parm1; }
	public void setParm1(String parm1) { this.parm1 = parm1; }
	public String getParm2() { return parm2; }
	public void setParm2(String parm2) { this.parm2 = parm2; }
	public String getState() { return state; }
	public void setState(String state) { this.state = state; }
	public Instant getProcessedAt() { return processedAt; }
	public void setProcessedAt(Instant processedAt) { this.processedAt = processedAt; }
	public String getErrorMessage() { return errorMessage; }
	public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
