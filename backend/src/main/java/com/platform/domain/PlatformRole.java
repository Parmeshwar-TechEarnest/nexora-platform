package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_role")
public class PlatformRole {

	@Id
	private UUID id;

	@Column(nullable = false, unique = true, length = 80)
	private String name;

	@Column(nullable = false, length = 255)
	private String description = "";

	@Column(nullable = false, length = 32)
	private String scope = "APPLICATION";

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public String getName() { return name; }
	public void setName(String name) { this.name = name; }
	public String getDescription() { return description; }
	public void setDescription(String description) { this.description = description; }
	public String getScope() { return scope; }
	public void setScope(String scope) { this.scope = scope; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
