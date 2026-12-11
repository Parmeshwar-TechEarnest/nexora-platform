package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ImportColumnMapRepository extends JpaRepository<ImportColumnMap, UUID> {

	List<ImportColumnMap> findByImportSet_IdOrderBySourceColumnAsc(UUID importSetId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("delete from ImportColumnMap map where map.importSet.id = :importSetId")
	void deleteByImportSetId(@Param("importSetId") UUID importSetId);

}
