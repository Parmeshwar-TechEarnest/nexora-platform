package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SavedListFilterRepository extends JpaRepository<SavedListFilter, UUID> {

	List<SavedListFilter> findByUserIdAndTableIdOrderByNameAsc(UUID userId, UUID tableId);

	@Query("""
			select f from SavedListFilter f
			where f.table.id = :tableId
			  and (f.userId = :userId or f.shared = true)
			order by f.shared desc, f.name asc
			""")
	List<SavedListFilter> findVisible(@Param("userId") UUID userId, @Param("tableId") UUID tableId);

	boolean existsByUserIdAndTableIdAndNameIgnoreCase(UUID userId, UUID tableId, String name);

	boolean existsByUserIdAndTableIdAndNameIgnoreCaseAndIdNot(UUID userId, UUID tableId, String name, UUID id);

	boolean existsByTableIdAndSharedTrueAndNameIgnoreCase(UUID tableId, String name);

	boolean existsByTableIdAndSharedTrueAndNameIgnoreCaseAndIdNot(UUID tableId, String name, UUID id);

}
