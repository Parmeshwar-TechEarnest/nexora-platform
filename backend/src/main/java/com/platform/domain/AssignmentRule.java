package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_assignment_rule")
public class AssignmentRule {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(nullable = false, length = 120)
	private String name;

	@Column(name = "table_id", nullable = false)
	private UUID tableId;

	@Column(name = "condition_field", nullable = false, length = 80)
	private String conditionField = "";

	@Column(name = "condition_value", nullable = false, length = 120)
	private String conditionValue = "";

	@Column(nullable = false, length = 32)
	private String strategy = "ROUND_ROBIN";

	@Column(name = "target_group", nullable = false, length = 120)
	private String targetGroup = "";

	@Column(name = "required_skill", nullable = false, length = 80)
	private String requiredSkill = "";

	@Column(name = "priority_order", nullable = false)
	private int priorityOrder = 100;

	@Column(name = "last_assigned_user", nullable = false, length = 120)
	private String lastAssignedUser = "";

	@Column(nullable = false)
	private boolean active = true;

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
	public String getConditionField() { return conditionField; }
	public void setConditionField(String conditionField) { this.conditionField = conditionField; }
	public String getConditionValue() { return conditionValue; }
	public void setConditionValue(String conditionValue) { this.conditionValue = conditionValue; }
	public String getStrategy() { return strategy; }
	public void setStrategy(String strategy) { this.strategy = strategy; }
	public String getTargetGroup() { return targetGroup; }
	public void setTargetGroup(String targetGroup) { this.targetGroup = targetGroup; }
	public String getRequiredSkill() { return requiredSkill; }
	public void setRequiredSkill(String requiredSkill) { this.requiredSkill = requiredSkill; }
	public int getPriorityOrder() { return priorityOrder; }
	public void setPriorityOrder(int priorityOrder) { this.priorityOrder = priorityOrder; }
	public String getLastAssignedUser() { return lastAssignedUser; }
	public void setLastAssignedUser(String lastAssignedUser) { this.lastAssignedUser = lastAssignedUser; }
	public boolean isActive() { return active; }
	public void setActive(boolean active) { this.active = active; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
