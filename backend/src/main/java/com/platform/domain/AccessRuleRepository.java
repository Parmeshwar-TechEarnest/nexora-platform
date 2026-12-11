package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface AccessRuleRepository extends JpaRepository<AccessRule, UUID> {

	@Query("""
			select rule from AccessRule rule
			left join fetch rule.group
			where rule.table.id = :tableId
			order by rule.createdAt
			""")
	List<AccessRule> findForTable(UUID tableId);

}
