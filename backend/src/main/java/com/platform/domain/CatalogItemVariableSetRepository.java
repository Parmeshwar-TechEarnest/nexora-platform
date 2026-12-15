package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CatalogItemVariableSetRepository extends JpaRepository<CatalogItemVariableSet, CatalogItemVariableSet.Key> {

	List<CatalogItemVariableSet> findByItemIdOrderByPositionAsc(UUID itemId);

	void deleteByItemId(UUID itemId);

}
