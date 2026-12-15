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
@Table(name = "catalog_item_variable_set")
@IdClass(CatalogItemVariableSet.Key.class)
public class CatalogItemVariableSet {

	@Id
	@Column(name = "item_id", nullable = false)
	private UUID itemId;

	@Id
	@Column(name = "set_id", nullable = false)
	private UUID setId;

	@Column(nullable = false)
	private int position;

	public UUID getItemId() {
		return itemId;
	}

	public void setItemId(UUID itemId) {
		this.itemId = itemId;
	}

	public UUID getSetId() {
		return setId;
	}

	public void setSetId(UUID setId) {
		this.setId = setId;
	}

	public int getPosition() {
		return position;
	}

	public void setPosition(int position) {
		this.position = position;
	}

	public static class Key implements Serializable {
		private UUID itemId;
		private UUID setId;

		public Key() {
		}

		public Key(UUID itemId, UUID setId) {
			this.itemId = itemId;
			this.setId = setId;
		}

		@Override
		public boolean equals(Object other) {
			if (this == other) {
				return true;
			}
			if (!(other instanceof Key key)) {
				return false;
			}
			return Objects.equals(itemId, key.itemId) && Objects.equals(setId, key.setId);
		}

		@Override
		public int hashCode() {
			return Objects.hash(itemId, setId);
		}
	}

}
