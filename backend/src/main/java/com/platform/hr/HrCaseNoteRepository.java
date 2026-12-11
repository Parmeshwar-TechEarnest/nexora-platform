package com.platform.hr;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface HrCaseNoteRepository extends JpaRepository<HrCaseNote, UUID> {

	List<HrCaseNote> findByHrCaseIdOrderByCreatedAtAsc(UUID caseId);

}
