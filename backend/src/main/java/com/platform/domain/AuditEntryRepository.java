package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AuditEntryRepository extends JpaRepository<AuditEntry, UUID> {

	List<AuditEntry> findByTableIdAndRecordIdOrderByCreatedAtAsc(UUID tableId, UUID recordId);

}
