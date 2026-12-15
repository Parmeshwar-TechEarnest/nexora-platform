package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlatformGroupRepository extends JpaRepository<PlatformGroup, UUID> {

	Optional<PlatformGroup> findByInstanceIdAndNameIgnoreCase(UUID instanceId, String name);

	List<PlatformGroup> findByInstanceIdOrderByNameAsc(UUID instanceId);

	boolean existsByIdAndInstanceId(UUID id, UUID instanceId);

	@Query("""
			select count(member) from PlatformGroup g
			join g.members member
			where g.id = :groupId and g.instance.id = :instanceId and member.id = :userId
			""")
	long countMembership(UUID groupId, UUID userId, UUID instanceId);

	@Query("""
			select g.id from PlatformGroup g
			join g.members member
			where member.id = :userId and g.instance.id = :instanceId
			""")
	List<UUID> findIdsForMember(UUID userId, UUID instanceId);

	@Query("""
			select lower(g.name) from PlatformGroup g
			join g.members member
			where member.id = :userId and g.instance.id = :instanceId
			""")
	List<String> findNamesForMember(UUID userId, UUID instanceId);

	@Query("""
			select g from PlatformGroup g
			join fetch g.instance
			where g.id = :id
			""")
	Optional<PlatformGroup> findWithInstance(UUID id);

	@Query("""
			select distinct role.code from PlatformGroup g
			join g.members member
			join g.roles role
			where member.id = :userId
			""")
	List<String> findRoleCodesForMember(UUID userId);

}
