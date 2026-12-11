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
		name = "sla_clock",
		uniqueConstraints = @UniqueConstraint(columnNames = {"definition_id", "record_id"})
)
public class SlaClock {

	@Id
	private UUID id;

	@Column(nullable = false)
	private UUID instanceId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "definition_id", nullable = false)
	private BehaviorDefinition definition;

	@Column(nullable = false)
	private UUID tableId;

	@Column(nullable = false)
	private UUID recordId;

	@Column(nullable = false)
	private Instant startedAt;

	private Instant pausedAt;

	@Column(nullable = false)
	private long pausedSeconds;

	@Column(nullable = false)
	private Instant breachAt;

	private Instant breachedAt;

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

	public BehaviorDefinition getDefinition() {
		return definition;
	}

	public void setDefinition(BehaviorDefinition definition) {
		this.definition = definition;
	}

	public UUID getTableId() {
		return tableId;
	}

	public void setTableId(UUID tableId) {
		this.tableId = tableId;
	}

	public UUID getRecordId() {
		return recordId;
	}

	public void setRecordId(UUID recordId) {
		this.recordId = recordId;
	}

	public Instant getStartedAt() {
		return startedAt;
	}

	public void setStartedAt(Instant startedAt) {
		this.startedAt = startedAt;
	}

	public Instant getPausedAt() {
		return pausedAt;
	}

	public void setPausedAt(Instant pausedAt) {
		this.pausedAt = pausedAt;
	}

	public long getPausedSeconds() {
		return pausedSeconds;
	}

	public void setPausedSeconds(long pausedSeconds) {
		this.pausedSeconds = pausedSeconds;
	}

	public Instant getBreachAt() {
		return breachAt;
	}

	public void setBreachAt(Instant breachAt) {
		this.breachAt = breachAt;
	}

	public Instant getBreachedAt() {
		return breachedAt;
	}

	public void setBreachedAt(Instant breachedAt) {
		this.breachedAt = breachedAt;
	}

}
