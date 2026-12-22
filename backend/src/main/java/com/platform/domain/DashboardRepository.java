package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DashboardRepository extends JpaRepository<Dashboard, UUID> {

	List<Dashboard> findByInstanceIdOrderByUpdatedAtDesc(UUID instanceId);

	Optional<Dashboard> findByIdAndInstanceId(UUID id, UUID instanceId);
}
