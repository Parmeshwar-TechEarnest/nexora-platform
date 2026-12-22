package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_script_include")
public class ScriptInclude {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(nullable = false, length = 120)
	private String name;

	@Column(name = "api_name", nullable = false, length = 120)
	private String apiName;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String description = "";

	@Column(nullable = false, columnDefinition = "TEXT")
	private String script = "";

	@Column(name = "client_callable", nullable = false)
	private boolean clientCallable;

	@Column(nullable = false)
	private boolean active = true;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public String getName() { return name; }
	public void setName(String name) { this.name = name; }
	public String getApiName() { return apiName; }
	public void setApiName(String apiName) { this.apiName = apiName; }
	public String getDescription() { return description; }
	public void setDescription(String description) { this.description = description; }
	public String getScript() { return script; }
	public void setScript(String script) { this.script = script; }
	public boolean isClientCallable() { return clientCallable; }
	public void setClientCallable(boolean clientCallable) { this.clientCallable = clientCallable; }
	public boolean isActive() { return active; }
	public void setActive(boolean active) { this.active = active; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
	public Instant getUpdatedAt() { return updatedAt; }
	public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
