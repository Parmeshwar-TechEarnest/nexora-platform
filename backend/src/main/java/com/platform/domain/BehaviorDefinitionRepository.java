package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BehaviorDefinitionRepository extends JpaRepository<BehaviorDefinition, UUID> {

	List<BehaviorDefinition> findByInstanceIdAndKindOrderByNameAsc(UUID instanceId, BehaviorKind kind);

	boolean existsByInstanceIdAndApplicationCodeAndKindAndName(UUID instanceId, String applicationCode, BehaviorKind kind, String name);

	java.util.Optional<BehaviorDefinition> findByInstanceIdAndApplicationCodeAndKindAndName(UUID instanceId, String applicationCode, BehaviorKind kind, String name);

}
