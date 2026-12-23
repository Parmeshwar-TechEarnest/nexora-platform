package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ScriptActionRepository extends JpaRepository<ScriptAction, UUID> {
	List<ScriptAction> findByInstanceIdOrderByNameAsc(UUID instanceId);
	List<ScriptAction> findByInstanceIdAndEventNameAndActiveTrue(UUID instanceId, String eventName);
}
