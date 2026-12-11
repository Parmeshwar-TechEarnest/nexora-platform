package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PackageUpgradeEventRepository extends JpaRepository<PackageUpgradeEvent, UUID> {

	List<PackageUpgradeEvent> findByInstanceIdOrderByCreatedAtDesc(UUID instanceId);

}
