package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ScriptLogRepository extends JpaRepository<ScriptLog, UUID> {

	List<ScriptLog> findTop50ByInstanceIdOrderByCreatedAtDesc(UUID instanceId);
}
