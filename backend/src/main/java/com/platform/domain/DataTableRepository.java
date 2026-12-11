package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DataTableRepository extends JpaRepository<DataTable, UUID> {

	@Query("""
			select distinct t from DataTable t
			join fetch t.application a
			join fetch a.instance
			where a.instance.id = :instanceId
			order by t.label
			""")
	List<DataTable> findForInstance(UUID instanceId);

	@Query("""
			select distinct t from DataTable t
			join t.application a
			join t.groups g
			join g.members m
			where a.instance.id = :instanceId and m.id = :userId
			order by t.label
			""")
	List<DataTable> findForMember(UUID instanceId, UUID userId);

	@Query("""
			select t from DataTable t
			join fetch t.application a
			join fetch a.instance
			left join fetch t.groups
			where t.id = :id
			""")
	Optional<DataTable> findDetailed(UUID id);

	boolean existsByApplicationIdAndName(UUID applicationId, String name);

	Optional<DataTable> findByApplicationIdAndName(UUID applicationId, String name);

	@Query("""
			select t from DataTable t
			join t.application a
			where a.instance.id = :instanceId and t.extendsTask = true
			""")
	List<DataTable> findTaskTables(UUID instanceId);

	List<DataTable> findByExtendsTable_Id(UUID extendsTableId);

}
