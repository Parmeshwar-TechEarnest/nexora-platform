package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CatalogOrderGuideRepository extends JpaRepository<CatalogOrderGuide, UUID> {

	List<CatalogOrderGuide> findByInstanceIdOrderByNameAsc(UUID instanceId);

	Optional<CatalogOrderGuide> findByIdAndInstanceId(UUID id, UUID instanceId);

	Optional<CatalogOrderGuide> findByInstanceIdAndNameIgnoreCase(UUID instanceId, String name);

}
