package com.platform.flows;

import com.platform.domain.FlowErrorLog;
import com.platform.domain.FlowErrorLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class FlowErrorLogService {

	private final FlowErrorLogRepository repository;

	public FlowErrorLogService(FlowErrorLogRepository repository) {
		this.repository = repository;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void record(
			UUID instanceId,
			UUID definitionId,
			UUID tableId,
			UUID recordId,
			UUID actorId,
			int stepIndex,
			String action,
			String errorMessage
	) {
		FlowErrorLog log = new FlowErrorLog();
		log.setId(UUID.randomUUID());
		log.setInstanceId(instanceId);
		log.setDefinitionId(definitionId);
		log.setTableId(tableId);
		log.setRecordId(recordId);
		log.setActorId(actorId);
		log.setStepIndex(stepIndex);
		log.setAction(action);
		log.setErrorMessage(errorMessage);
		log.setCreatedAt(Instant.now());
		repository.save(log);
	}

	@Transactional(readOnly = true)
	public List<FlowErrorLog> recent(UUID instanceId, UUID definitionId) {
		return repository.findTop50ByInstanceIdAndDefinitionIdOrderByCreatedAtDesc(instanceId, definitionId);
	}

}
