package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
		name = "package_version",
		uniqueConstraints = @UniqueConstraint(columnNames = {"code", "version_number"})
)
public class PackageVersion {

	@Id
	private UUID id;

	@Column(nullable = false, length = 50)
	private String code;

	@Column(name = "version_number", nullable = false)
	private int versionNumber;

	@Column(nullable = false, length = 200)
	private String name;

	@Column(nullable = false, length = 500)
	private String description;

	@Column(nullable = false, columnDefinition = "text")
	private String definition;

	@Column(name = "release_track", nullable = false, length = 20)
	private String releaseTrack = "STABLE";

	@Column(nullable = false)
	private Instant publishedAt;

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public String getCode() {
		return code;
	}

	public void setCode(String code) {
		this.code = code;
	}

	public int getVersionNumber() {
		return versionNumber;
	}

	public void setVersionNumber(int versionNumber) {
		this.versionNumber = versionNumber;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public String getDefinition() {
		return definition;
	}

	public void setDefinition(String definition) {
		this.definition = definition;
	}

	public String getReleaseTrack() {
		return releaseTrack;
	}

	public void setReleaseTrack(String releaseTrack) {
		this.releaseTrack = releaseTrack;
	}

	public Instant getPublishedAt() {
		return publishedAt;
	}

	public void setPublishedAt(Instant publishedAt) {
		this.publishedAt = publishedAt;
	}

}
