package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CatalogRequestAnswerRepository extends JpaRepository<CatalogRequestAnswer, UUID> {

	List<CatalogRequestAnswer> findByInstanceIdAndRequestRecordIdOrderByCreatedAtAsc(UUID instanceId, UUID requestRecordId);

}
