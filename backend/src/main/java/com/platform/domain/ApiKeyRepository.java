package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiKeyRepository extends JpaRepository<ApiKey, UUID> {

	List<ApiKey> findByInstanceIdOrderByCreatedAtDesc(UUID instanceId);

	Optional<ApiKey> findByTokenHashAndRevokedAtIsNull(String tokenHash);

	Optional<ApiKey> findByIdAndInstanceId(UUID id, UUID instanceId);

}
