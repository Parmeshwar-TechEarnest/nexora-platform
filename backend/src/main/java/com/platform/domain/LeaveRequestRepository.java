package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, UUID> {
	List<LeaveRequest> findTop50ByInstanceIdOrderByCreatedAtDesc(UUID instanceId);
	Optional<LeaveRequest> findByIdAndInstanceId(UUID id, UUID instanceId);
}
