package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ui_policy")
public class UiPolicy {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "table_id", nullable = false)
	private DataTable table;

	@Column(name = "when_field", nullable = false, length = 80)
	private String whenField;

	@Column(name = "when_value", nullable = false, length = 200)
	private String whenValue;

	@Column(name = "conditions_json", nullable = false, columnDefinition = "TEXT")
	private String conditionsJson;

	@Column(name = "then_field", nullable = false, length = 80)
	private String thenField;

	@Column(nullable = false, length = 20)
	private String effect;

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

	public String getWhenField() {
		return whenField;
	}

	public void setWhenField(String whenField) {
		this.whenField = whenField;
	}

	public String getWhenValue() {
		return whenValue;
	}

	public void setWhenValue(String whenValue) {
		this.whenValue = whenValue;
	}

	public String getConditionsJson() {
		return conditionsJson;
	}

	public void setConditionsJson(String conditionsJson) {
		this.conditionsJson = conditionsJson;
	}

	public String getThenField() {
		return thenField;
	}

	public void setThenField(String thenField) {
		this.thenField = thenField;
	}

	public String getEffect() {
		return effect;
	}

	public void setEffect(String effect) {
		this.effect = effect;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

}
