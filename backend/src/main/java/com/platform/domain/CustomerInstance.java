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
@Table(name = "customer_instance")
public class CustomerInstance {

	@Id
	private UUID id;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false, unique = true)
	private String slug;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "client_id")
	private ClientAccount client;

	@Column(nullable = false, length = 20)
	private String environment = "PRODUCTION";

	@Column(nullable = false)
	private Instant createdAt;

	@Column(name = "people_limit")
	private Integer peopleLimit;

	@Column(name = "requests_per_minute")
	private Integer requestsPerMinute;

	@Column(name = "storage_limit_mb")
	private Integer storageLimitMb;

	@Column(name = "sso_enabled", nullable = false)
	private boolean ssoEnabled;

	@Column(name = "identity_provider_address", length = 200)
	private String identityProviderAddress;

	@Column(name = "identity_provider_secret", length = 80)
	private String identityProviderSecret;

	@Column(name = "database_name", length = 63)
	private String databaseName;

	@Column(name = "release_track", nullable = false, length = 20)
	private String releaseTrack = "STABLE";

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getSlug() {
		return slug;
	}

	public void setSlug(String slug) {
		this.slug = slug;
	}

	public ClientAccount getClient() {
		return client;
	}

	public void setClient(ClientAccount client) {
		this.client = client;
	}

	public String getEnvironment() {
		return environment;
	}

	public void setEnvironment(String environment) {
		this.environment = environment;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

	public Integer getPeopleLimit() {
		return peopleLimit;
	}

	public void setPeopleLimit(Integer peopleLimit) {
		this.peopleLimit = peopleLimit;
	}

	public Integer getRequestsPerMinute() {
		return requestsPerMinute;
	}

	public void setRequestsPerMinute(Integer requestsPerMinute) {
		this.requestsPerMinute = requestsPerMinute;
	}

	public Integer getStorageLimitMb() {
		return storageLimitMb;
	}

	public void setStorageLimitMb(Integer storageLimitMb) {
		this.storageLimitMb = storageLimitMb;
	}

	public boolean isSsoEnabled() {
		return ssoEnabled;
	}

	public void setSsoEnabled(boolean ssoEnabled) {
		this.ssoEnabled = ssoEnabled;
	}

	public String getIdentityProviderAddress() {
		return identityProviderAddress;
	}

	public void setIdentityProviderAddress(String identityProviderAddress) {
		this.identityProviderAddress = identityProviderAddress;
	}

	public String getIdentityProviderSecret() {
		return identityProviderSecret;
	}

	public void setIdentityProviderSecret(String identityProviderSecret) {
		this.identityProviderSecret = identityProviderSecret;
	}

	public String getDatabaseName() {
		return databaseName;
	}

	public void setDatabaseName(String databaseName) {
		this.databaseName = databaseName;
	}

	public String getReleaseTrack() {
		return releaseTrack;
	}

	public void setReleaseTrack(String releaseTrack) {
		this.releaseTrack = releaseTrack;
	}

}
