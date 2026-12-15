package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CatalogCategoryRepository extends JpaRepository<CatalogCategory, UUID> {

	List<CatalogCategory> findByCatalogIdOrderByPositionAscNameAsc(UUID catalogId);

	Optional<CatalogCategory> findByIdAndInstanceId(UUID id, UUID instanceId);

	void deleteByCatalogId(UUID catalogId);

}
