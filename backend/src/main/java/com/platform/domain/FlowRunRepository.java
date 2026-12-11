package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface FlowRunRepository extends JpaRepository<FlowRun, UUID> {

	boolean existsByDefinitionIdAndRecordId(UUID definitionId, UUID recordId);

}
