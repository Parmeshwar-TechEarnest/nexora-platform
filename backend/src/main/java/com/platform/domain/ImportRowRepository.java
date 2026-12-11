package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ImportRowRepository extends JpaRepository<ImportRow, UUID> {

	List<ImportRow> findByImportSet_IdOrderByPositionAsc(UUID importSetId);

}
