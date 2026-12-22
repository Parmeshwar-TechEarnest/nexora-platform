package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_role_inheritance")
public class RoleInheritance {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "parent_role", nullable = false, length = 80)
	private String parentRole;

	@Column(name = "child_role", nullable = false, length = 80)
	private String childRole;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public String getParentRole() { return parentRole; }
	public void setParentRole(String parentRole) { this.parentRole = parentRole; }
	public String getChildRole() { return childRole; }
	public void setChildRole(String childRole) { this.childRole = childRole; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
