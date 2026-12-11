package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ScheduledJobRunRepository extends JpaRepository<ScheduledJobRun, UUID> {

	List<ScheduledJobRun> findByJobIdOrderByRanAtDesc(UUID jobId);

	List<ScheduledJobRun> findTop20ByJobIdOrderByRanAtDesc(UUID jobId);

	long countByJobIdAndSucceededFalse(UUID jobId);

}
