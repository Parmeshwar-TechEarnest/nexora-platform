package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CatalogQuestionRepository extends JpaRepository<CatalogQuestion, UUID> {

	List<CatalogQuestion> findByItemIdOrderByPositionAsc(UUID itemId);

	void deleteByItemId(UUID itemId);

}
