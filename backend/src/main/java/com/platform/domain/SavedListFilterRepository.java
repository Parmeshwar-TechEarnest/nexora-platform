package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SavedListFilterRepository extends JpaRepository<SavedListFilter, UUID> {

	List<SavedListFilter> findByUserIdAndTableIdOrderByNameAsc(UUID userId, UUID tableId);

	boolean existsByUserIdAndTableIdAndNameIgnoreCase(UUID userId, UUID tableId, String name);

	boolean existsByUserIdAndTableIdAndNameIgnoreCaseAndIdNot(UUID userId, UUID tableId, String name, UUID id);

}
