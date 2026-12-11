package com.platform.domain;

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
		name = "installed_application",
		uniqueConstraints = @UniqueConstraint(columnNames = {"instance_id", "code"})
)
public class InstalledApplication {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "instance_id", nullable = false)
	private CustomerInstance instance;

	@Column(nullable = false)
	private String code;

	@Column(nullable = false)
	private Instant installedAt;

	@Column(name = "version_number", nullable = false)
	private int versionNumber;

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

	public String getCode() {
		return code;
	}

	public void setCode(String code) {
		this.code = code;
	}

	public Instant getInstalledAt() {
		return installedAt;
	}

	public void setInstalledAt(Instant installedAt) {
		this.installedAt = installedAt;
	}

	public int getVersionNumber() {
		return versionNumber;
	}

	public void setVersionNumber(int versionNumber) {
		this.versionNumber = versionNumber;
	}

}
