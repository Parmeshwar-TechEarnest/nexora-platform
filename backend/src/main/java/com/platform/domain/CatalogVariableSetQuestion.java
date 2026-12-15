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
@Table(name = "catalog_variable_set_question")
public class CatalogVariableSetQuestion {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "set_id", nullable = false)
	private CatalogVariableSet variableSet;

	@Column(nullable = false, length = 200)
	private String label;

	@Enumerated(EnumType.STRING)
	@Column(name = "field_type", nullable = false, length = 20)
	private FieldType fieldType;

	@Column(nullable = false)
	private boolean required;

	@Column(columnDefinition = "text")
	private String choices;

	@Column(name = "reference_table", length = 200)
	private String referenceTable;

	@Column(nullable = false)
	private int position;

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public CatalogVariableSet getVariableSet() {
		return variableSet;
	}

	public void setVariableSet(CatalogVariableSet variableSet) {
		this.variableSet = variableSet;
	}

	public String getLabel() {
		return label;
	}

	public void setLabel(String label) {
		this.label = label;
	}

	public FieldType getFieldType() {
		return fieldType;
	}

	public void setFieldType(FieldType fieldType) {
		this.fieldType = fieldType;
	}

	public boolean isRequired() {
		return required;
	}

	public void setRequired(boolean required) {
		this.required = required;
	}

	public String getChoices() {
		return choices;
	}

	public void setChoices(String choices) {
		this.choices = choices;
	}

	public String getReferenceTable() {
		return referenceTable;
	}

	public void setReferenceTable(String referenceTable) {
		this.referenceTable = referenceTable;
	}

	public int getPosition() {
		return position;
	}

	public void setPosition(int position) {
		this.position = position;
	}

}
