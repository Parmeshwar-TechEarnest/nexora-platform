package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_business_calendar")
public class BusinessCalendar {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(nullable = false, length = 120)
	private String name;

	@Column(nullable = false, length = 64)
	private String timezone = "UTC";

	@Column(name = "work_days", nullable = false, length = 64)
	private String workDays = "MON,TUE,WED,THU,FRI";

	@Column(name = "start_hour", nullable = false)
	private int startHour = 9;

	@Column(name = "end_hour", nullable = false)
	private int endHour = 17;

	@Column(name = "holidays_csv", nullable = false, columnDefinition = "TEXT")
	private String holidaysCsv = "";

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public String getName() { return name; }
	public void setName(String name) { this.name = name; }
	public String getTimezone() { return timezone; }
	public void setTimezone(String timezone) { this.timezone = timezone; }
	public String getWorkDays() { return workDays; }
	public void setWorkDays(String workDays) { this.workDays = workDays; }
	public int getStartHour() { return startHour; }
	public void setStartHour(int startHour) { this.startHour = startHour; }
	public int getEndHour() { return endHour; }
	public void setEndHour(int endHour) { this.endHour = endHour; }
	public String getHolidaysCsv() { return holidaysCsv; }
	public void setHolidaysCsv(String holidaysCsv) { this.holidaysCsv = holidaysCsv; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
