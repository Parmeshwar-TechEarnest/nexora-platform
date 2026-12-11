package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface RelatedListRepository extends JpaRepository<RelatedList, UUID> {

	List<RelatedList> findByTableIdOrderByPositionAsc(UUID tableId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("delete from RelatedList list where list.table.id = :tableId")
	void deleteForTable(UUID tableId);

}
