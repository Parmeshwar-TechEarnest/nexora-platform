package com.platform.hr;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface HrCaseCounterRepository extends JpaRepository<HrCaseCounter, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select counter from HrCaseCounter counter where counter.instanceId = :instanceId")
	Optional<HrCaseCounter> lock(UUID instanceId);

}
