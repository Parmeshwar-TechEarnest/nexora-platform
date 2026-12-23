package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EventQueueItemRepository extends JpaRepository<EventQueueItem, UUID> {
	List<EventQueueItem> findTop50ByInstanceIdOrderByCreatedAtDesc(UUID instanceId);
	List<EventQueueItem> findByInstanceIdAndStateOrderByCreatedAtAsc(UUID instanceId, String state);
}
