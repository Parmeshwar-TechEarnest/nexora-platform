package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceCatalogRepository extends JpaRepository<ServiceCatalog, UUID> {

	List<ServiceCatalog> findByInstanceIdOrderByNameAsc(UUID instanceId);

	Optional<ServiceCatalog> findByInstanceIdAndApplicationCodeAndName(UUID instanceId, String applicationCode, String name);

}
