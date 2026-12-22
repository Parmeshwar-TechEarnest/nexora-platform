package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "hr_attendance_regularization")
public class AttendanceRegularization {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(nullable = false, length = 120)
	private String username;

	@Column(name = "work_date", nullable = false)
	private LocalDate workDate;

	@Column(name = "requested_check_in", nullable = false, length = 16)
	private String requestedCheckIn;

	@Column(name = "requested_check_out", nullable = false, length = 16)
	private String requestedCheckOut;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String reason = "";

	@Column(nullable = false, length = 24)
	private String status = "PENDING";

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public UUID getUserId() { return userId; }
	public void setUserId(UUID userId) { this.userId = userId; }
	public String getUsername() { return username; }
	public void setUsername(String username) { this.username = username; }
	public LocalDate getWorkDate() { return workDate; }
	public void setWorkDate(LocalDate workDate) { this.workDate = workDate; }
	public String getRequestedCheckIn() { return requestedCheckIn; }
	public void setRequestedCheckIn(String requestedCheckIn) { this.requestedCheckIn = requestedCheckIn; }
	public String getRequestedCheckOut() { return requestedCheckOut; }
	public void setRequestedCheckOut(String requestedCheckOut) { this.requestedCheckOut = requestedCheckOut; }
	public String getReason() { return reason; }
	public void setReason(String reason) { this.reason = reason; }
	public String getStatus() { return status; }
	public void setStatus(String status) { this.status = status; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
