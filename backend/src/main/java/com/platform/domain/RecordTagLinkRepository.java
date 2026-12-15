package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecordTagLinkRepository extends JpaRepository<RecordTagLink, RecordTagLink.Key> {

	@Query("""
			select l from RecordTagLink l
			join fetch l.tag t
			where t.table.id = :tableId
			order by t.name asc
			""")
	List<RecordTagLink> findForTable(@Param("tableId") UUID tableId);

	@Query("""
			select l from RecordTagLink l
			join fetch l.tag t
			where t.table.id = :tableId and l.recordId = :recordId
			order by t.name asc
			""")
	List<RecordTagLink> findForRecord(@Param("tableId") UUID tableId, @Param("recordId") UUID recordId);

	Optional<RecordTagLink> findByTagIdAndRecordId(UUID tagId, UUID recordId);

	long countByTagId(UUID tagId);

	void deleteByTagIdAndRecordId(UUID tagId, UUID recordId);

}
