package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BusinessCalendarRepository extends JpaRepository<BusinessCalendar, UUID> {
	List<BusinessCalendar> findByInstanceIdOrderByNameAsc(UUID instanceId);
	Optional<BusinessCalendar> findByIdAndInstanceId(UUID id, UUID instanceId);
}
