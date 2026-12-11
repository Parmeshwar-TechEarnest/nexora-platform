package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InstalledApplicationRepository extends JpaRepository<InstalledApplication, UUID> {

	List<InstalledApplication> findByInstanceId(UUID instanceId);

	Optional<InstalledApplication> findByInstanceIdAndCode(UUID instanceId, String code);

	boolean existsByInstanceIdAndCode(UUID instanceId, String code);

}
