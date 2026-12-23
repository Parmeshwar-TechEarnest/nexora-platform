package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_atf_suite")
public class AtfSuite {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(nullable = false, length = 120)
	private String name;

	@Column(name = "table_id", nullable = false)
	private UUID tableId;

	@Column(name = "assert_min_records", nullable = false)
	private int assertMinRecords;

	@Column(name = "last_status", nullable = false, length = 24)
	private String lastStatus = "NOT_RUN";

	@Column(name = "last_message", nullable = false, columnDefinition = "TEXT")
	private String lastMessage = "";

	@Column(name = "last_run_at")
	private Instant lastRunAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public String getName() { return name; }
	public void setName(String name) { this.name = name; }
	public UUID getTableId() { return tableId; }
	public void setTableId(UUID tableId) { this.tableId = tableId; }
	public int getAssertMinRecords() { return assertMinRecords; }
	public void setAssertMinRecords(int assertMinRecords) { this.assertMinRecords = assertMinRecords; }
	public String getLastStatus() { return lastStatus; }
	public void setLastStatus(String lastStatus) { this.lastStatus = lastStatus; }
	public String getLastMessage() { return lastMessage; }
	public void setLastMessage(String lastMessage) { this.lastMessage = lastMessage; }
	public Instant getLastRunAt() { return lastRunAt; }
	public void setLastRunAt(Instant lastRunAt) { this.lastRunAt = lastRunAt; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
