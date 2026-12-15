package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KnowledgeArticleRepository extends JpaRepository<KnowledgeArticle, UUID> {

	List<KnowledgeArticle> findByInstanceIdOrderByUpdatedAtDesc(UUID instanceId);

	List<KnowledgeArticle> findByKnowledgeBaseIdOrderByTitleAsc(UUID knowledgeBaseId);

	List<KnowledgeArticle> findByInstanceIdAndStateOrderByTitleAsc(UUID instanceId, String state);

	Optional<KnowledgeArticle> findByIdAndInstanceId(UUID id, UUID instanceId);

	long countByKnowledgeBaseId(UUID knowledgeBaseId);

	long countByInstanceId(UUID instanceId);

}
