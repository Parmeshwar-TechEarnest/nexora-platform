package com.platform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "catalog_order_guide_item")
@IdClass(CatalogOrderGuideItem.Key.class)
public class CatalogOrderGuideItem {

	@Id
	@Column(name = "guide_id", nullable = false)
	private UUID guideId;

	@Id
	@Column(name = "item_id", nullable = false)
	private UUID itemId;

	@Column(nullable = false)
	private int position;

	public UUID getGuideId() {
		return guideId;
	}

	public void setGuideId(UUID guideId) {
		this.guideId = guideId;
	}

	public UUID getItemId() {
		return itemId;
	}

	public void setItemId(UUID itemId) {
		this.itemId = itemId;
	}

	public int getPosition() {
		return position;
	}

	public void setPosition(int position) {
		this.position = position;
	}

	public static class Key implements Serializable {
		private UUID guideId;
		private UUID itemId;

		public Key() {
		}

		public Key(UUID guideId, UUID itemId) {
			this.guideId = guideId;
			this.itemId = itemId;
		}

		@Override
		public boolean equals(Object other) {
			if (this == other) {
				return true;
			}
			if (!(other instanceof Key key)) {
				return false;
			}
			return Objects.equals(guideId, key.guideId) && Objects.equals(itemId, key.itemId);
		}

		@Override
		public int hashCode() {
			return Objects.hash(guideId, itemId);
		}
	}

}
