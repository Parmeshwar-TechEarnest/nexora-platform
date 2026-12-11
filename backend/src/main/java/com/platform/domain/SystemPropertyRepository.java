package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SystemPropertyRepository extends JpaRepository<SystemProperty, UUID> {

	List<SystemProperty> findByInstanceIdOrderByNameAsc(UUID instanceId);

	Optional<SystemProperty> findByInstanceIdAndName(UUID instanceId, String name);

}
