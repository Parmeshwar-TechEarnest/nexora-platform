package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface UpdateSetChangeRepository extends JpaRepository<UpdateSetChange, UUID> {

	List<UpdateSetChange> findByUpdateSet_IdOrderByPositionAsc(UUID updateSetId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("delete from UpdateSetChange change where change.updateSet.id = :updateSetId")
	void deleteByUpdateSetId(@Param("updateSetId") UUID updateSetId);

}
