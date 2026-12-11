package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ScheduledJobRepository extends JpaRepository<ScheduledJob, UUID> {

	List<ScheduledJob> findByInstanceIdOrderByNameAsc(UUID instanceId);

}
