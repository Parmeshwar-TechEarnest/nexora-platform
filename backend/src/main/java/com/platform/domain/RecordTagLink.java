package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "record_tag_link")
@IdClass(RecordTagLink.Key.class)
public class RecordTagLink {

	@Id
	@Column(name = "tag_id", nullable = false)
	private UUID tagId;

	@Id
	@Column(name = "record_id", nullable = false)
	private UUID recordId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "tag_id", nullable = false, insertable = false, updatable = false)
	private RecordTag tag;

	@Column(name = "tagged_by", nullable = false)
	private UUID taggedBy;

	@Column(name = "tagged_at", nullable = false)
	private Instant taggedAt;

	public UUID getTagId() {
		return tagId;
	}

	public void setTagId(UUID tagId) {
		this.tagId = tagId;
	}

	public UUID getRecordId() {
		return recordId;
	}

	public void setRecordId(UUID recordId) {
		this.recordId = recordId;
	}

	public RecordTag getTag() {
		return tag;
	}

	public void setTag(RecordTag tag) {
		this.tag = tag;
		if (tag != null) {
			this.tagId = tag.getId();
		}
	}

	public UUID getTaggedBy() {
		return taggedBy;
	}

	public void setTaggedBy(UUID taggedBy) {
		this.taggedBy = taggedBy;
	}

	public Instant getTaggedAt() {
		return taggedAt;
	}

	public void setTaggedAt(Instant taggedAt) {
		this.taggedAt = taggedAt;
	}

	public static class Key implements Serializable {
		private UUID tagId;
		private UUID recordId;

		public Key() {
		}

		public Key(UUID tagId, UUID recordId) {
			this.tagId = tagId;
			this.recordId = recordId;
		}

		@Override
		public boolean equals(Object other) {
			if (this == other) {
				return true;
			}
			if (!(other instanceof Key key)) {
				return false;
			}
			return Objects.equals(tagId, key.tagId) && Objects.equals(recordId, key.recordId);
		}

		@Override
		public int hashCode() {
			return Objects.hash(tagId, recordId);
		}
	}
}
