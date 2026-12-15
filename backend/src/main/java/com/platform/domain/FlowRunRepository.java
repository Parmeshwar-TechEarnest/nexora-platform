package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FlowRunRepository extends JpaRepository<FlowRun, UUID> {

	boolean existsByDefinitionIdAndRecordId(UUID definitionId, UUID recordId);

	List<FlowRun> findByInstance_IdAndDefinition_IdOrderByStartedAtDesc(UUID instanceId, UUID definitionId);

	Optional<FlowRun> findByIdAndInstance_Id(UUID id, UUID instanceId);

}
