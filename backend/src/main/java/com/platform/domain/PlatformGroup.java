package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "platform_group")
public class PlatformGroup {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "instance_id", nullable = false)
	private CustomerInstance instance;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private Instant createdAt;

	@ManyToMany
	@JoinTable(
			name = "group_member",
			joinColumns = @JoinColumn(name = "group_id"),
			inverseJoinColumns = @JoinColumn(name = "user_id")
	)
	private Set<PlatformUser> members = new HashSet<>();

	@ManyToMany
	@JoinTable(
			name = "group_role",
			joinColumns = @JoinColumn(name = "group_id"),
			inverseJoinColumns = @JoinColumn(name = "role_id")
	)
	private Set<RoleDefinition> roles = new HashSet<>();

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public CustomerInstance getInstance() {
		return instance;
	}

	public void setInstance(CustomerInstance instance) {
		this.instance = instance;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

	public Set<PlatformUser> getMembers() {
		return members;
	}

	public void setMembers(Set<PlatformUser> members) {
		this.members = members;
	}

	public Set<RoleDefinition> getRoles() {
		return roles;
	}

	public void setRoles(Set<RoleDefinition> roles) {
		this.roles = roles;
	}

}
