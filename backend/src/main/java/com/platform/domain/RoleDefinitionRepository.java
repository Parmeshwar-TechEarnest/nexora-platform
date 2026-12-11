package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoleDefinitionRepository extends JpaRepository<RoleDefinition, UUID> {

	List<RoleDefinition> findByInstanceIdOrderByNameAsc(UUID instanceId);

	Optional<RoleDefinition> findByInstanceIdAndCode(UUID instanceId, String code);

}
