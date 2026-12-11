package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "scheduled_job")
public class ScheduledJob {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(nullable = false, length = 80)
	private String name;

	@Column(nullable = false)
	private int hour;

	@Column(nullable = false)
	private int minute;

	@Column(name = "schedule_kind", nullable = false, length = 20)
	private String scheduleKind = "DAILY";

	@Column(name = "every_minutes")
	private Integer everyMinutes;

	@Column(name = "action_code", nullable = false, length = 40)
	private String actionCode = "RECORD_RUN";

	@Column(name = "action_detail", length = 80)
	private String actionDetail;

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

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public int getHour() {
		return hour;
	}

	public void setHour(int hour) {
		this.hour = hour;
	}

	public int getMinute() {
		return minute;
	}

	public void setMinute(int minute) {
		this.minute = minute;
	}

	public String getScheduleKind() {
		return scheduleKind;
	}

	public void setScheduleKind(String scheduleKind) {
		this.scheduleKind = scheduleKind;
	}

	public Integer getEveryMinutes() {
		return everyMinutes;
	}

	public void setEveryMinutes(Integer everyMinutes) {
		this.everyMinutes = everyMinutes;
	}

	public String getActionCode() {
		return actionCode;
	}

	public void setActionCode(String actionCode) {
		this.actionCode = actionCode;
	}

	public String getActionDetail() {
		return actionDetail;
	}

	public void setActionDetail(String actionDetail) {
		this.actionDetail = actionDetail;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

}
