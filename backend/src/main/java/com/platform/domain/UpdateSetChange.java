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

import java.util.UUID;

@Entity
@Table(name = "update_set_change")
public class UpdateSetChange {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "update_set_id", nullable = false)
	private UpdateSet updateSet;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private UpdateKind kind;

	@Column(nullable = false, length = 200)
	private String target;

	@Column(nullable = false, columnDefinition = "text")
	private String detail;

	@Column(nullable = false)
	private int position;

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public UpdateSet getUpdateSet() {
		return updateSet;
	}

	public void setUpdateSet(UpdateSet updateSet) {
		this.updateSet = updateSet;
	}

	public UpdateKind getKind() {
		return kind;
	}

	public void setKind(UpdateKind kind) {
		this.kind = kind;
	}

	public String getTarget() {
		return target;
	}

	public void setTarget(String target) {
		this.target = target;
	}

	public String getDetail() {
		return detail;
	}

	public void setDetail(String detail) {
		this.detail = detail;
	}

	public int getPosition() {
		return position;
	}

	public void setPosition(int position) {
		this.position = position;
	}

}
