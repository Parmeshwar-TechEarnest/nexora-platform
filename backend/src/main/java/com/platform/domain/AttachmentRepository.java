package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface AttachmentRepository extends JpaRepository<Attachment, UUID> {

	List<Attachment> findByTableIdAndRecordIdOrderByCreatedAtAsc(UUID tableId, UUID recordId);

	@Query("select coalesce(sum(attachment.byteSize), 0) from Attachment attachment where attachment.table.application.instance.id = :instanceId")
	long sumByteSizeByInstanceId(@Param("instanceId") UUID instanceId);

}
