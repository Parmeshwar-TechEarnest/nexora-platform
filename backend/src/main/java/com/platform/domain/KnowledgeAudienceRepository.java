package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface KnowledgeAudienceRepository extends JpaRepository<KnowledgeAudience, UUID> {

	List<KnowledgeAudience> findByTargetKindAndTargetIdOrderByCreatedAtAsc(String targetKind, UUID targetId);

	void deleteByTargetKindAndTargetId(String targetKind, UUID targetId);

}
