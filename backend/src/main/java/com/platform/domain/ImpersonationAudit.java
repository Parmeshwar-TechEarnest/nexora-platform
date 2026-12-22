package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_impersonation_audit")
public class ImpersonationAudit {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "admin_user_id", nullable = false)
	private UUID adminUserId;

	@Column(name = "admin_username", nullable = false, length = 120)
	private String adminUsername;

	@Column(name = "target_user_id", nullable = false)
	private UUID targetUserId;

	@Column(name = "target_username", nullable = false, length = 120)
	private String targetUsername;

	@Column(name = "started_at", nullable = false)
	private Instant startedAt;

	@Column(name = "ended_at")
	private Instant endedAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public UUID getAdminUserId() { return adminUserId; }
	public void setAdminUserId(UUID adminUserId) { this.adminUserId = adminUserId; }
	public String getAdminUsername() { return adminUsername; }
	public void setAdminUsername(String adminUsername) { this.adminUsername = adminUsername; }
	public UUID getTargetUserId() { return targetUserId; }
	public void setTargetUserId(UUID targetUserId) { this.targetUserId = targetUserId; }
	public String getTargetUsername() { return targetUsername; }
	public void setTargetUsername(String targetUsername) { this.targetUsername = targetUsername; }
	public Instant getStartedAt() { return startedAt; }
	public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
	public Instant getEndedAt() { return endedAt; }
	public void setEndedAt(Instant endedAt) { this.endedAt = endedAt; }
}
