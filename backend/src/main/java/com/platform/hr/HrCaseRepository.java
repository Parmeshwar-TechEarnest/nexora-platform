package com.platform.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HrCaseRepository extends JpaRepository<HrCase, UUID> {

	@Query("""
			select hrCase from HrCase hrCase
			where hrCase.instance.id = :instanceId
			and hrCase.parent is null
			and (:admin = true or hrCase.openedFor.id = :userId or hrCase.openedBy.id = :userId)
			order by hrCase.createdAt desc
			""")
	List<HrCase> listVisible(UUID instanceId, UUID userId, boolean admin);

	@Query("""
			select hrCase from HrCase hrCase
			left join fetch hrCase.service
			join fetch hrCase.openedBy
			join fetch hrCase.openedFor
			where hrCase.id = :id and hrCase.instance.id = :instanceId
			""")
	Optional<HrCase> findDetailed(UUID instanceId, UUID id);

	List<HrCase> findByParentIdOrderByCreatedAtAsc(UUID parentId);

}
