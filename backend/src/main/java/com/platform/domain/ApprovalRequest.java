package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "approval_request")
public class ApprovalRequest {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "instance_id", nullable = false)
	private CustomerInstance instance;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "flow_run_id", nullable = false)
	private FlowRun flowRun;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "asked_user_id", nullable = false)
	private PlatformUser askedUser;

	@Column(nullable = false, length = 20)
	private String decision;

	@Column(nullable = false)
	private Instant askedAt;

	private Instant decidedAt;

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

	public FlowRun getFlowRun() {
		return flowRun;
	}

	public void setFlowRun(FlowRun flowRun) {
		this.flowRun = flowRun;
	}

	public PlatformUser getAskedUser() {
		return askedUser;
	}

	public void setAskedUser(PlatformUser askedUser) {
		this.askedUser = askedUser;
	}

	public String getDecision() {
		return decision;
	}

	public void setDecision(String decision) {
		this.decision = decision;
	}

	public Instant getAskedAt() {
		return askedAt;
	}

	public void setAskedAt(Instant askedAt) {
		this.askedAt = askedAt;
	}

	public Instant getDecidedAt() {
		return decidedAt;
	}

	public void setDecidedAt(Instant decidedAt) {
		this.decidedAt = decidedAt;
	}

}
