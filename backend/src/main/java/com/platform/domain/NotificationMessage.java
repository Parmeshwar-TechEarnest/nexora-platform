package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_message")
public class NotificationMessage {

	@Id
	private UUID id;

	@Column(nullable = false)
	private UUID instanceId;

	@Column(nullable = false)
	private UUID recipientId;

	@Column(nullable = false, length = 200)
	private String definitionName;

	@Column(nullable = false, columnDefinition = "text")
	private String subject;

	@Column(nullable = false, columnDefinition = "text")
	private String body;

	private UUID tableId;

	private UUID recordId;

	@Column(nullable = false)
	private Instant createdAt;

	private Instant emailedAt;

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public UUID getInstanceId() {
		return instanceId;
	}

	public void setInstanceId(UUID instanceId) {
		this.instanceId = instanceId;
	}

	public UUID getRecipientId() {
		return recipientId;
	}

	public void setRecipientId(UUID recipientId) {
		this.recipientId = recipientId;
	}

	public String getDefinitionName() {
		return definitionName;
	}

	public void setDefinitionName(String definitionName) {
		this.definitionName = definitionName;
	}

	public String getSubject() {
		return subject;
	}

	public void setSubject(String subject) {
		this.subject = subject;
	}

	public String getBody() {
		return body;
	}

	public void setBody(String body) {
		this.body = body;
	}

	public UUID getTableId() {
		return tableId;
	}

	public void setTableId(UUID tableId) {
		this.tableId = tableId;
	}

	public UUID getRecordId() {
		return recordId;
	}

	public void setRecordId(UUID recordId) {
		this.recordId = recordId;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

	public Instant getEmailedAt() {
		return emailedAt;
	}

	public void setEmailedAt(Instant emailedAt) {
		this.emailedAt = emailedAt;
	}

}
