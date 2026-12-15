package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KnowledgeCategoryRepository extends JpaRepository<KnowledgeCategory, UUID> {

	List<KnowledgeCategory> findByKnowledgeBaseIdOrderByPositionAscNameAsc(UUID knowledgeBaseId);

	Optional<KnowledgeCategory> findByIdAndInstanceId(UUID id, UUID instanceId);

}
