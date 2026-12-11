package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "related_list")
public class RelatedList {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "table_id", nullable = false)
	private DataTable table;

	@Column(nullable = false)
	private String label;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "related_table_id", nullable = false)
	private DataTable relatedTable;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "reference_field_id", nullable = false)
	private FieldDefinition referenceField;

	@Column(name = "list_position", nullable = false)
	private int position;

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

	public String getLabel() {
		return label;
	}

	public void setLabel(String label) {
		this.label = label;
	}

	public DataTable getRelatedTable() {
		return relatedTable;
	}

	public void setRelatedTable(DataTable relatedTable) {
		this.relatedTable = relatedTable;
	}

	public FieldDefinition getReferenceField() {
		return referenceField;
	}

	public void setReferenceField(FieldDefinition referenceField) {
		this.referenceField = referenceField;
	}

	public int getPosition() {
		return position;
	}

	public void setPosition(int position) {
		this.position = position;
	}

}
