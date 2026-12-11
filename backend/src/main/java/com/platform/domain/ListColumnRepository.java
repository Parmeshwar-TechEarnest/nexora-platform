package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface ListColumnRepository extends JpaRepository<ListColumn, UUID> {

	List<ListColumn> findByListIdOrderByPositionAsc(UUID listId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("delete from ListColumn column where column.list.id = :listId")
	void deleteForList(UUID listId);

}
