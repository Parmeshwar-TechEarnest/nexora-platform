package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FieldDependencyRepository extends JpaRepository<FieldDependency, UUID> {

	List<FieldDependency> findByInstanceIdAndTableIdOrderByControllerFieldAsc(UUID instanceId, UUID tableId);
}
