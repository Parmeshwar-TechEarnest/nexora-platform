package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "list_layout")
public class ListLayout {

	@Id
	private UUID id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "table_id", nullable = false, unique = true)
	private DataTable table;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "sort_field_id")
	private FieldDefinition sortField;

	@Column(name = "sort_direction", nullable = false, length = 4)
	private String sortDirection;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "filter_field_id")
	private FieldDefinition filterField;

	@Column(name = "filter_value", length = 500)
	private String filterValue;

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

	public FieldDefinition getSortField() {
		return sortField;
	}

	public void setSortField(FieldDefinition sortField) {
		this.sortField = sortField;
	}

	public String getSortDirection() {
		return sortDirection;
	}

	public void setSortDirection(String sortDirection) {
		this.sortDirection = sortDirection;
	}

	public FieldDefinition getFilterField() {
		return filterField;
	}

	public void setFilterField(FieldDefinition filterField) {
		this.filterField = filterField;
	}

	public String getFilterValue() {
		return filterValue;
	}

	public void setFilterValue(String filterValue) {
		this.filterValue = filterValue;
	}

}
