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

	@Column(name = "work_mode", nullable = false, length = 32)
	private String workMode = "OFFICE";

	@Column(name = "check_in_location", nullable = false, length = 255)
	private String checkInLocation = "";

	@Column(name = "check_out_location", nullable = false, length = 255)
	private String checkOutLocation = "";

	@Column(name = "check_in_lat")
	private Double checkInLat;

	@Column(name = "check_in_lng")
	private Double checkInLng;

	@Column(name = "check_out_lat")
	private Double checkOutLat;

	@Column(name = "check_out_lng")
	private Double checkOutLng;

	@Column(name = "total_minutes", nullable = false)
	private int totalMinutes;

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
	public String getWorkMode() { return workMode; }
	public void setWorkMode(String workMode) { this.workMode = workMode; }
	public String getCheckInLocation() { return checkInLocation; }
	public void setCheckInLocation(String checkInLocation) { this.checkInLocation = checkInLocation; }
	public String getCheckOutLocation() { return checkOutLocation; }
	public void setCheckOutLocation(String checkOutLocation) { this.checkOutLocation = checkOutLocation; }
	public Double getCheckInLat() { return checkInLat; }
	public void setCheckInLat(Double checkInLat) { this.checkInLat = checkInLat; }
	public Double getCheckInLng() { return checkInLng; }
	public void setCheckInLng(Double checkInLng) { this.checkInLng = checkInLng; }
	public Double getCheckOutLat() { return checkOutLat; }
	public void setCheckOutLat(Double checkOutLat) { this.checkOutLat = checkOutLat; }
	public Double getCheckOutLng() { return checkOutLng; }
	public void setCheckOutLng(Double checkOutLng) { this.checkOutLng = checkOutLng; }
	public int getTotalMinutes() { return totalMinutes; }
	public void setTotalMinutes(int totalMinutes) { this.totalMinutes = totalMinutes; }
}
