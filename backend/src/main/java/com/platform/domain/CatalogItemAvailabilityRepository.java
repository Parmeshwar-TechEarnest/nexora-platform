package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CatalogItemAvailabilityRepository extends JpaRepository<CatalogItemAvailability, UUID> {

	List<CatalogItemAvailability> findByItemIdOrderByCreatedAtAsc(UUID itemId);

	void deleteByItemId(UUID itemId);

}
