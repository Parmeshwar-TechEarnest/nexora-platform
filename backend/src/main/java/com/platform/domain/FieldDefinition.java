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
@Table(name = "field_definition")
public class FieldDefinition {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "table_id", nullable = false)
	private DataTable table;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String label;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private FieldType fieldType;

	@Column(nullable = false)
	private boolean required;

	@Column(name = "field_position", nullable = false)
	private int position;

	@Column
	private String choices;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reference_table_id")
	private DataTable referenceTable;

	@Enumerated(EnumType.STRING)
	@Column(name = "journal_kind")
	private JournalKind journalKind;

	@Enumerated(EnumType.STRING)
	@Column(name = "reference_target", nullable = false, length = 20)
	private ReferenceTarget referenceTarget = ReferenceTarget.TABLE;

	@Column(name = "help_text", length = 500)
	private String helpText;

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

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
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

	public int getPosition() {
		return position;
	}

	public void setPosition(int position) {
		this.position = position;
	}

	public String getChoices() {
		return choices;
	}

	public void setChoices(String choices) {
		this.choices = choices;
	}

	public DataTable getReferenceTable() {
		return referenceTable;
	}

	public void setReferenceTable(DataTable referenceTable) {
		this.referenceTable = referenceTable;
	}

	public JournalKind getJournalKind() {
		return journalKind;
	}

	public void setJournalKind(JournalKind journalKind) {
		this.journalKind = journalKind;
	}

	public ReferenceTarget getReferenceTarget() {
		return referenceTarget == null ? ReferenceTarget.TABLE : referenceTarget;
	}

	public void setReferenceTarget(ReferenceTarget referenceTarget) {
		this.referenceTarget = referenceTarget;
	}

	public String getHelpText() {
		return helpText;
	}

	public void setHelpText(String helpText) {
		this.helpText = helpText;
	}

}
