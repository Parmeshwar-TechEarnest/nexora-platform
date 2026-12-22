package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceLogRepository extends JpaRepository<AttendanceLog, UUID> {
	Optional<AttendanceLog> findByInstanceIdAndUserIdAndWorkDate(UUID instanceId, UUID userId, LocalDate workDate);
	List<AttendanceLog> findTop30ByInstanceIdAndUserIdOrderByWorkDateDesc(UUID instanceId, UUID userId);
}
