package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "access_rule")
public class AccessRule {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "table_id", nullable = false)
	private DataTable table;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private AccessOperation operation;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private AccessDecision decision;

	@Enumerated(EnumType.STRING)
	@Column(name = "subject_kind", nullable = false, length = 10)
	private AccessSubject subjectKind;

	@Column(name = "role_name", length = 50)
	private String roleName;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "group_id")
	private PlatformGroup group;

	@Column(name = "field_name", length = 100)
	private String fieldName;

	@Enumerated(EnumType.STRING)
	@Column(name = "row_condition", length = 40)
	private RowCondition rowCondition;

	@Column(name = "row_conditions_json", columnDefinition = "TEXT")
	private String rowConditionsJson;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public DataTable getTable() {
		return table;
	}

	public void setTable(DataTable table) {
		this.table = table;
	}

	public AccessOperation getOperation() {
		return operation;
	}

	public void setOperation(AccessOperation operation) {
		this.operation = operation;
	}

	public AccessDecision getDecision() {
		return decision;
	}

	public void setDecision(AccessDecision decision) {
		this.decision = decision;
	}

	public AccessSubject getSubjectKind() {
		return subjectKind;
	}

	public void setSubjectKind(AccessSubject subjectKind) {
		this.subjectKind = subjectKind;
	}

	public String getRoleName() {
		return roleName;
	}

	public void setRoleName(String roleName) {
		this.roleName = roleName;
	}

	public PlatformGroup getGroup() {
		return group;
	}

	public void setGroup(PlatformGroup group) {
		this.group = group;
	}

	public String getFieldName() {
		return fieldName;
	}

	public void setFieldName(String fieldName) {
		this.fieldName = fieldName;
	}

	public RowCondition getRowCondition() {
		return rowCondition;
	}

	public void setRowCondition(RowCondition rowCondition) {
		this.rowCondition = rowCondition;
	}

	public String getRowConditionsJson() {
		return rowConditionsJson;
	}

	public void setRowConditionsJson(String rowConditionsJson) {
		this.rowConditionsJson = rowConditionsJson;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

}
