package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "data_table")
public class DataTable {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "application_id", nullable = false)
	private PlatformApplication application;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String label;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "extends_table_id")
	private DataTable extendsTable;

	@Column(name = "storage_name", nullable = false, unique = true, length = 63)
	private String storageName;

	@Enumerated(EnumType.STRING)
	@Column(name = "table_kind", nullable = false, length = 20)
	private TableKind tableKind = TableKind.CUSTOM;

	@Column(name = "extends_task", nullable = false)
	private boolean extendsTask;

	@Column(name = "number_prefix", length = 10)
	private String numberPrefix;

	@Column(nullable = false)
	private Instant createdAt;

	@ManyToMany
	@JoinTable(
			name = "table_access",
			joinColumns = @JoinColumn(name = "table_id"),
			inverseJoinColumns = @JoinColumn(name = "group_id")
	)
	private Set<PlatformGroup> groups = new HashSet<>();

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public PlatformApplication getApplication() {
		return application;
	}

	public void setApplication(PlatformApplication application) {
		this.application = application;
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

	public DataTable getExtendsTable() {
		return extendsTable;
	}

	public void setExtendsTable(DataTable extendsTable) {
		this.extendsTable = extendsTable;
	}

	public String getStorageName() {
		return storageName;
	}

	public void setStorageName(String storageName) {
		this.storageName = storageName;
	}

	public TableKind getTableKind() {
		return tableKind;
	}

	public void setTableKind(TableKind tableKind) {
		this.tableKind = tableKind;
	}

	public boolean isExtendsTask() {
		return extendsTask;
	}

	public void setExtendsTask(boolean extendsTask) {
		this.extendsTask = extendsTask;
	}

	public String getNumberPrefix() {
		return numberPrefix;
	}

	public void setNumberPrefix(String numberPrefix) {
		this.numberPrefix = numberPrefix;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

	public Set<PlatformGroup> getGroups() {
		return groups;
	}

	public void setGroups(Set<PlatformGroup> groups) {
		this.groups = groups;
	}

}
