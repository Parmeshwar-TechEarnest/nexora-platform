package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SavedReportRepository extends JpaRepository<SavedReport, UUID> {

	List<SavedReport> findByInstanceIdOrderByNameAsc(UUID instanceId);

	boolean existsByInstanceIdAndNameIgnoreCase(UUID instanceId, String name);

	Optional<SavedReport> findByIdAndInstanceId(UUID id, UUID instanceId);

}
