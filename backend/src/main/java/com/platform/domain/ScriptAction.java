package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_script_action")
public class ScriptAction {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(nullable = false, length = 120)
	private String name;

	@Column(name = "event_name", nullable = false, length = 120)
	private String eventName;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String script = "";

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
	public String getEventName() { return eventName; }
	public void setEventName(String eventName) { this.eventName = eventName; }
	public String getScript() { return script; }
	public void setScript(String script) { this.script = script; }
	public boolean isActive() { return active; }
	public void setActive(boolean active) { this.active = active; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
