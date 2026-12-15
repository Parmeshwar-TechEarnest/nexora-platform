package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CatalogVariableSetRepository extends JpaRepository<CatalogVariableSet, UUID> {

	List<CatalogVariableSet> findByInstanceIdOrderByNameAsc(UUID instanceId);

	Optional<CatalogVariableSet> findByIdAndInstanceId(UUID id, UUID instanceId);

	Optional<CatalogVariableSet> findByInstanceIdAndNameIgnoreCase(UUID instanceId, String name);

}
