package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EventRegistryEntryRepository extends JpaRepository<EventRegistryEntry, UUID> {
	List<EventRegistryEntry> findByInstanceIdOrderByEventNameAsc(UUID instanceId);
}
