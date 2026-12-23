package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "itsm_problem")
public class ItsmProblem {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(nullable = false, length = 40)
	private String number;

	@Column(name = "short_description", nullable = false, length = 255)
	private String shortDescription;

	@Column(name = "root_cause", nullable = false, columnDefinition = "TEXT")
	private String rootCause = "";

	@Column(nullable = false, columnDefinition = "TEXT")
	private String workaround = "";

	@Column(name = "known_error", nullable = false)
	private boolean knownError;

	@Column(nullable = false, length = 32)
	private String state = "OPEN";

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public String getNumber() { return number; }
	public void setNumber(String number) { this.number = number; }
	public String getShortDescription() { return shortDescription; }
	public void setShortDescription(String shortDescription) { this.shortDescription = shortDescription; }
	public String getRootCause() { return rootCause; }
	public void setRootCause(String rootCause) { this.rootCause = rootCause; }
	public String getWorkaround() { return workaround; }
	public void setWorkaround(String workaround) { this.workaround = workaround; }
	public boolean isKnownError() { return knownError; }
	public void setKnownError(boolean knownError) { this.knownError = knownError; }
	public String getState() { return state; }
	public void setState(String state) { this.state = state; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
