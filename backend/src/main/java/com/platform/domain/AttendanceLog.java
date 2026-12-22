package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "hr_attendance_log")
public class AttendanceLog {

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

	@Column(name = "check_in_at")
	private Instant checkInAt;

	@Column(name = "check_out_at")
	private Instant checkOutAt;

	@Column(nullable = false, length = 24)
	private String status = "CHECKED_IN";

	@Column(nullable = false, columnDefinition = "TEXT")
	private String note = "";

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
	public Instant getCheckInAt() { return checkInAt; }
	public void setCheckInAt(Instant checkInAt) { this.checkInAt = checkInAt; }
	public Instant getCheckOutAt() { return checkOutAt; }
	public void setCheckOutAt(Instant checkOutAt) { this.checkOutAt = checkOutAt; }
	public String getStatus() { return status; }
	public void setStatus(String status) { this.status = status; }
	public String getNote() { return note; }
	public void setNote(String note) { this.note = note; }
}
