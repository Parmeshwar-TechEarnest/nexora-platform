package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CatalogVariableSetQuestionRepository extends JpaRepository<CatalogVariableSetQuestion, UUID> {

	List<CatalogVariableSetQuestion> findByVariableSetIdOrderByPositionAsc(UUID setId);

	void deleteByVariableSetId(UUID setId);

}
