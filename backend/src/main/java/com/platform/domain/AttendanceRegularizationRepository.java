package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceRegularizationRepository extends JpaRepository<AttendanceRegularization, UUID> {
	List<AttendanceRegularization> findTop50ByInstanceIdOrderByCreatedAtDesc(UUID instanceId);
	Optional<AttendanceRegularization> findByIdAndInstanceId(UUID id, UUID instanceId);
}
