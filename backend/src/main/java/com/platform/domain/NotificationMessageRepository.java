package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NotificationMessageRepository extends JpaRepository<NotificationMessage, UUID> {

	List<NotificationMessage> findByInstanceIdAndRecipientIdOrderByCreatedAtAsc(UUID instanceId, UUID recipientId);

}
