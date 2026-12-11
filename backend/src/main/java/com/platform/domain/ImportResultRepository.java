package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ImportResultRepository extends JpaRepository<ImportResult, UUID> {

	Optional<ImportResult> findByImportRow_Id(UUID importRowId);

}
