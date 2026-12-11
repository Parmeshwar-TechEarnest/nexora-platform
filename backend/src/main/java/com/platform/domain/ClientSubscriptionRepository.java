package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ClientSubscriptionRepository extends JpaRepository<ClientSubscription, UUID> {

	Optional<ClientSubscription> findByClientId(UUID clientId);

}
