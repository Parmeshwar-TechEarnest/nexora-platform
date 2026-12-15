package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecordTagRepository extends JpaRepository<RecordTag, UUID> {

	List<RecordTag> findByTable_IdOrderByNameAsc(UUID tableId);

	@Query("""
			select t from RecordTag t
			where t.table.id = :tableId and lower(t.name) = lower(:name)
			""")
	Optional<RecordTag> findByTableAndName(@Param("tableId") UUID tableId, @Param("name") String name);

}
