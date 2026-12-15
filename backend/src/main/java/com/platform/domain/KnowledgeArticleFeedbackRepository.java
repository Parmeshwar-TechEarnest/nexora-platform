package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface KnowledgeArticleFeedbackRepository extends JpaRepository<KnowledgeArticleFeedback, UUID> {

	Optional<KnowledgeArticleFeedback> findByArticleIdAndUserId(UUID articleId, UUID userId);

}
