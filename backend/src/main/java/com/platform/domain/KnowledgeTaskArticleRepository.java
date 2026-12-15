package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KnowledgeTaskArticleRepository extends JpaRepository<KnowledgeTaskArticle, UUID> {

	List<KnowledgeTaskArticle> findByTableIdAndRecordIdOrderByCreatedAtAsc(UUID tableId, UUID recordId);

	Optional<KnowledgeTaskArticle> findByIdAndInstanceId(UUID id, UUID instanceId);

	boolean existsByTableIdAndRecordIdAndArticleId(UUID tableId, UUID recordId, UUID articleId);

}
