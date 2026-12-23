package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AtfSuiteRepository extends JpaRepository<AtfSuite, UUID> {
	List<AtfSuite> findByInstanceIdOrderByNameAsc(UUID instanceId);
	Optional<AtfSuite> findByIdAndInstanceId(UUID id, UUID instanceId);
}
