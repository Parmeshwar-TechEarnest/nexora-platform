package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_cmdb_relationship")
public class CmdbRelationship {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "from_table_id", nullable = false)
	private UUID fromTableId;

	@Column(name = "from_record_id", nullable = false)
	private UUID fromRecordId;

	@Column(name = "from_label", nullable = false, length = 160)
	private String fromLabel = "";

	@Column(name = "relationship_type", nullable = false, length = 60)
	private String relationshipType;

	@Column(name = "to_table_id", nullable = false)
	private UUID toTableId;

	@Column(name = "to_record_id", nullable = false)
	private UUID toRecordId;

	@Column(name = "to_label", nullable = false, length = 160)
	private String toLabel = "";

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	public UUID getId() { return id; }
	public void setId(UUID id) { this.id = id; }
	public UUID getInstanceId() { return instanceId; }
	public void setInstanceId(UUID instanceId) { this.instanceId = instanceId; }
	public UUID getFromTableId() { return fromTableId; }
	public void setFromTableId(UUID fromTableId) { this.fromTableId = fromTableId; }
	public UUID getFromRecordId() { return fromRecordId; }
	public void setFromRecordId(UUID fromRecordId) { this.fromRecordId = fromRecordId; }
	public String getFromLabel() { return fromLabel; }
	public void setFromLabel(String fromLabel) { this.fromLabel = fromLabel; }
	public String getRelationshipType() { return relationshipType; }
	public void setRelationshipType(String relationshipType) { this.relationshipType = relationshipType; }
	public UUID getToTableId() { return toTableId; }
	public void setToTableId(UUID toTableId) { this.toTableId = toTableId; }
	public UUID getToRecordId() { return toRecordId; }
	public void setToRecordId(UUID toRecordId) { this.toRecordId = toRecordId; }
	public String getToLabel() { return toLabel; }
	public void setToLabel(String toLabel) { this.toLabel = toLabel; }
	public Instant getCreatedAt() { return createdAt; }
	public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
