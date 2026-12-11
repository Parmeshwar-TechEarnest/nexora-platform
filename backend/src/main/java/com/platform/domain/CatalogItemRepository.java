package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CatalogItemRepository extends JpaRepository<CatalogItem, UUID> {

	List<CatalogItem> findByCatalogIdOrderByNameAsc(UUID catalogId);

	Optional<CatalogItem> findByCatalogIdAndName(UUID catalogId, String name);

}
