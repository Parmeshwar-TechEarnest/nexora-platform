package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KnowledgeBaseRepository extends JpaRepository<KnowledgeBase, UUID> {

	List<KnowledgeBase> findByInstanceIdOrderByNameAsc(UUID instanceId);

	Optional<KnowledgeBase> findByIdAndInstanceId(UUID id, UUID instanceId);

	Optional<KnowledgeBase> findByInstanceIdAndNameIgnoreCase(UUID instanceId, String name);

	long countByInstanceId(UUID instanceId);

}
