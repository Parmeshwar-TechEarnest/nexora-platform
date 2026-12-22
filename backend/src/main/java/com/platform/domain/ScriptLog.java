package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_script_log")
public class ScriptLog {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "source_type", nullable = false, length = 40)
	private String sourceType;

	@Column(name = "source_name", nullable = false, length = 120)
	private String sourceName;

	@Column(nullable = false, length = 16)
	private String level;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String message;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public String getSourceType() { return sourceType; }
	public void setSourceType(String sourceType) { this.sourceType = sourceType; }
	public String getSourceName() { return sourceName; }
	public void setSourceName(String sourceName) { this.sourceName = sourceName; }
	public String getLevel() { return level; }
	public void setLevel(String level) { this.level = level; }
	public String getMessage() { return message; }
	public void setMessage(String message) { this.message = message; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
