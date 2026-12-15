package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
		name = "knowledge_article",
		uniqueConstraints = @UniqueConstraint(columnNames = {"instance_id", "number"})
)
public class KnowledgeArticle {

	@Id
	private UUID id;

	@Column(name = "instance_id", nullable = false)
	private UUID instanceId;

	@Column(name = "knowledge_base_id", nullable = false)
	private UUID knowledgeBaseId;

	@Column(name = "category_id")
	private UUID categoryId;

	@Column(nullable = false, length = 40)
	private String number;

	@Column(nullable = false, length = 200)
	private String title;

	@Column(nullable = false, columnDefinition = "text")
	private String body;

	@Column(nullable = false, length = 20)
	private String state;

	@Column(nullable = false)
	private int version;

	@Column(name = "view_count", nullable = false)
	private int viewCount;

	@Column(name = "helpful_count", nullable = false)
	private int helpfulCount;

	@Column(name = "not_helpful_count", nullable = false)
	private int notHelpfulCount;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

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

	public UUID getKnowledgeBaseId() {
		return knowledgeBaseId;
	}

	public void setKnowledgeBaseId(UUID knowledgeBaseId) {
		this.knowledgeBaseId = knowledgeBaseId;
	}

	public UUID getCategoryId() {
		return categoryId;
	}

	public void setCategoryId(UUID categoryId) {
		this.categoryId = categoryId;
	}

	public String getNumber() {
		return number;
	}

	public void setNumber(String number) {
		this.number = number;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public String getBody() {
		return body;
	}

	public void setBody(String body) {
		this.body = body;
	}

	public String getState() {
		return state;
	}

	public void setState(String state) {
		this.state = state;
	}

	public int getVersion() {
		return version;
	}

	public void setVersion(int version) {
		this.version = version;
	}

	public int getViewCount() {
		return viewCount;
	}

	public void setViewCount(int viewCount) {
		this.viewCount = viewCount;
	}

	public int getHelpfulCount() {
		return helpfulCount;
	}

	public void setHelpfulCount(int helpfulCount) {
		this.helpfulCount = helpfulCount;
	}

	public int getNotHelpfulCount() {
		return notHelpfulCount;
	}

	public void setNotHelpfulCount(int notHelpfulCount) {
		this.notHelpfulCount = notHelpfulCount;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public void setUpdatedAt(Instant updatedAt) {
		this.updatedAt = updatedAt;
	}

}
