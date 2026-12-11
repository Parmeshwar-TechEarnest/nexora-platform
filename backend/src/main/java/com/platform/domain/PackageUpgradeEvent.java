package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "package_upgrade_event")
public class PackageUpgradeEvent {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "application_code", nullable = false, length = 50)
	private String applicationCode;

	@Column(name = "from_version", nullable = false)
	private int fromVersion;

	@Column(name = "to_version", nullable = false)
	private int toVersion;

	@Column(name = "release_track", nullable = false, length = 20)
	private String releaseTrack;

	@Column(name = "created_by", nullable = false)
	private UUID createdBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public UUID getInstanceId() {
		return instanceId;
	}

	public void setInstanceId(UUID instanceId) {
		this.instanceId = instanceId;
	}

	public String getApplicationCode() {
		return applicationCode;
	}

	public void setApplicationCode(String applicationCode) {
		this.applicationCode = applicationCode;
	}

	public int getFromVersion() {
		return fromVersion;
	}

	public void setFromVersion(int fromVersion) {
		this.fromVersion = fromVersion;
	}

	public int getToVersion() {
		return toVersion;
	}

	public void setToVersion(int toVersion) {
		this.toVersion = toVersion;
	}

	public String getReleaseTrack() {
		return releaseTrack;
	}

	public void setReleaseTrack(String releaseTrack) {
		this.releaseTrack = releaseTrack;
	}

	public UUID getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(UUID createdBy) {
		this.createdBy = createdBy;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

}
