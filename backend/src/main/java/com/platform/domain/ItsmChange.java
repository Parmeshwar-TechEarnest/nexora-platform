package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "itsm_change_request")
public class ItsmChange {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(nullable = false, length = 40)
	private String number;

	@Column(name = "short_description", nullable = false, length = 255)
	private String shortDescription;

	@Column(nullable = false, length = 24)
	private String risk = "MEDIUM";

	@Column(nullable = false, length = 32)
	private String state = "ASSESS";

	@Column(name = "cab_approved_by", nullable = false, length = 120)
	private String cabApprovedBy = "";

	@Column(name = "implementation_plan", nullable = false, columnDefinition = "TEXT")
	private String implementationPlan = "";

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
	public String getRisk() { return risk; }
	public void setRisk(String risk) { this.risk = risk; }
	public String getState() { return state; }
	public void setState(String state) { this.state = state; }
	public String getCabApprovedBy() { return cabApprovedBy; }
	public void setCabApprovedBy(String cabApprovedBy) { this.cabApprovedBy = cabApprovedBy; }
	public String getImplementationPlan() { return implementationPlan; }
	public void setImplementationPlan(String implementationPlan) { this.implementationPlan = implementationPlan; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
