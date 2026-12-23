package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "itsm_on_call_shift")
public class ItsmOnCallShift {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "team_name", nullable = false, length = 120)
	private String teamName;

	@Column(name = "primary_agent", nullable = false, length = 120)
	private String primaryAgent;

	@Column(name = "backup_agent", nullable = false, length = 120)
	private String backupAgent = "";

	@Column(name = "shift_window", nullable = false, length = 120)
	private String shiftWindow = "24x7";

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public String getTeamName() { return teamName; }
	public void setTeamName(String teamName) { this.teamName = teamName; }
	public String getPrimaryAgent() { return primaryAgent; }
	public void setPrimaryAgent(String primaryAgent) { this.primaryAgent = primaryAgent; }
	public String getBackupAgent() { return backupAgent; }
	public void setBackupAgent(String backupAgent) { this.backupAgent = backupAgent; }
	public String getShiftWindow() { return shiftWindow; }
	public void setShiftWindow(String shiftWindow) { this.shiftWindow = shiftWindow; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
