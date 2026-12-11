package com.platform.hr;

import com.platform.domain.CustomerInstance;
import com.platform.domain.PlatformUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
		name = "hr_case",
		uniqueConstraints = @UniqueConstraint(columnNames = {"instance_id", "case_number"})
)
public class HrCase {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "instance_id", nullable = false)
	private CustomerInstance instance;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "parent_id")
	private HrCase parent;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "service_id")
	private HrService service;

	@Column(nullable = false)
	private String caseNumber;

	@Column(nullable = false)
	private String subject;

	@Column(nullable = false)
	private String description;

	@Column(nullable = false)
	private String state;

	@Column(nullable = false)
	private String center;

	@Column(nullable = false)
	private boolean restricted;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "opened_by", nullable = false)
	private PlatformUser openedBy;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "opened_for", nullable = false)
	private PlatformUser openedFor;

	@Column(nullable = false)
	private Instant createdAt;

	@Column(nullable = false)
	private Instant updatedAt;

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

	public HrCase getParent() {
		return parent;
	}

	public void setParent(HrCase parent) {
		this.parent = parent;
	}

	public HrService getService() {
		return service;
	}

	public void setService(HrService service) {
		this.service = service;
	}

	public String getCaseNumber() {
		return caseNumber;
	}

	public void setCaseNumber(String caseNumber) {
		this.caseNumber = caseNumber;
	}

	public String getSubject() {
		return subject;
	}

	public void setSubject(String subject) {
		this.subject = subject;
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public String getState() {
		return state;
	}

	public void setState(String state) {
		this.state = state;
	}

	public String getCenter() {
		return center;
	}

	public void setCenter(String center) {
		this.center = center;
	}

	public boolean isRestricted() {
		return restricted;
	}

	public void setRestricted(boolean restricted) {
		this.restricted = restricted;
	}

	public PlatformUser getOpenedBy() {
		return openedBy;
	}

	public void setOpenedBy(PlatformUser openedBy) {
		this.openedBy = openedBy;
	}

	public PlatformUser getOpenedFor() {
		return openedFor;
	}

	public void setOpenedFor(PlatformUser openedFor) {
		this.openedFor = openedFor;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public void setUpdatedAt(Instant updatedAt) {
		this.updatedAt = updatedAt;
	}

}
