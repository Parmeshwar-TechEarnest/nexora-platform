package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TransformMapRepository extends JpaRepository<TransformMap, UUID> {
	List<TransformMap> findByInstanceIdOrderByNameAsc(UUID instanceId);
}
