package com.platform.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface TaskCounterRepository extends JpaRepository<TaskCounter, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select counter from TaskCounter counter where counter.tableId = :tableId")
	Optional<TaskCounter> lock(UUID tableId);

}
