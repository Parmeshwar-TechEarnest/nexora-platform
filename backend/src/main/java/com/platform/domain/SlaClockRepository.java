package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SlaClockRepository extends JpaRepository<SlaClock, UUID> {

	Optional<SlaClock> findByDefinitionIdAndRecordId(UUID definitionId, UUID recordId);

	List<SlaClock> findByRecordIdOrderByStartedAtAsc(UUID recordId);

	List<SlaClock> findByBreachedAtIsNullAndPausedAtIsNullAndBreachAtLessThanEqual(Instant now);

}
