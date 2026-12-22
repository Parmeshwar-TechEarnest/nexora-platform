package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CmdbRelationshipRepository extends JpaRepository<CmdbRelationship, UUID> {

	List<CmdbRelationship> findByInstanceIdOrderByCreatedAtDesc(UUID instanceId);
}
