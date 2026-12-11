package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PlatformApplicationRepository extends JpaRepository<PlatformApplication, UUID> {

	Optional<PlatformApplication> findByInstanceIdAndSlug(UUID instanceId, String slug);

}
