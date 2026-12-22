package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ScriptIncludeRepository extends JpaRepository<ScriptInclude, UUID> {

	List<ScriptInclude> findByInstanceIdOrderByNameAsc(UUID instanceId);
}
