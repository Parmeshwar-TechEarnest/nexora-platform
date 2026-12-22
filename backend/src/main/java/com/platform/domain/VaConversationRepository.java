package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VaConversationRepository extends JpaRepository<VaConversation, UUID> {
	List<VaConversation> findByInstanceIdAndUserIdOrderByUpdatedAtDesc(UUID instanceId, UUID userId);
	Optional<VaConversation> findByIdAndInstanceId(UUID id, UUID instanceId);
}
