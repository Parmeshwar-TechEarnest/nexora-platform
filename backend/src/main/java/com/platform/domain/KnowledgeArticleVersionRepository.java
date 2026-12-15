package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface KnowledgeArticleVersionRepository extends JpaRepository<KnowledgeArticleVersion, UUID> {

	List<KnowledgeArticleVersion> findByArticleIdOrderByVersionDesc(UUID articleId);

}
