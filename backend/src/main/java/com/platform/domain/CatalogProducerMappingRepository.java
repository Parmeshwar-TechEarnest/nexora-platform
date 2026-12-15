package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CatalogProducerMappingRepository extends JpaRepository<CatalogProducerMapping, UUID> {

	List<CatalogProducerMapping> findByItemIdOrderByPositionAsc(UUID itemId);

	void deleteByItemId(UUID itemId);

}
