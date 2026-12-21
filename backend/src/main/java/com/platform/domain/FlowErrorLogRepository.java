package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FlowErrorLogRepository extends JpaRepository<FlowErrorLog, UUID> {

	List<FlowErrorLog> findTop50ByInstanceIdAndDefinitionIdOrderByCreatedAtDesc(UUID instanceId, UUID definitionId);

}
