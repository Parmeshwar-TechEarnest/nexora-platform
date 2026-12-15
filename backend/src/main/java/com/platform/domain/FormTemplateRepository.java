package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FormTemplateRepository extends JpaRepository<FormTemplate, UUID> {

	List<FormTemplate> findByUserIdAndTable_IdOrderByNameAsc(UUID userId, UUID tableId);

	@Query("""
			select count(t) > 0 from FormTemplate t
			where t.userId = :userId and t.table.id = :tableId and lower(t.name) = lower(:name)
			""")
	boolean existsByUserAndTableAndName(
			@Param("userId") UUID userId,
			@Param("tableId") UUID tableId,
			@Param("name") String name
	);

	Optional<FormTemplate> findByIdAndUserIdAndTable_Id(UUID id, UUID userId, UUID tableId);

}
