package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssignmentRuleRepository extends JpaRepository<AssignmentRule, UUID> {
	List<AssignmentRule> findByInstanceIdOrderByPriorityOrderAscNameAsc(UUID instanceId);
	List<AssignmentRule> findByInstanceIdAndTableIdAndActiveTrueOrderByPriorityOrderAsc(UUID instanceId, UUID tableId);
}
