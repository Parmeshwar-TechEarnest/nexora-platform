package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ItsmChangeRepository extends JpaRepository<ItsmChange, UUID> {
	List<ItsmChange> findTop50ByInstanceIdOrderByCreatedAtDesc(UUID instanceId);
	Optional<ItsmChange> findByIdAndInstanceId(UUID id, UUID instanceId);
}
