package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PlatformUserRepository extends JpaRepository<PlatformUser, UUID> {

	Optional<PlatformUser> findByUsername(String username);

	Optional<PlatformUser> findByInstanceIdAndUsername(UUID instanceId, String username);

	boolean existsByUsername(String username);

	boolean existsByInstanceIdAndUsername(UUID instanceId, String username);

	Optional<PlatformUser> findFirstByInstanceIdAndRole(UUID instanceId, String role);

	boolean existsByIdAndInstanceIdAndActiveTrue(UUID id, UUID instanceId);

	java.util.List<PlatformUser> findByInstanceIdOrderByDisplayNameAsc(UUID instanceId);

	long countByInstanceId(UUID instanceId);

}
