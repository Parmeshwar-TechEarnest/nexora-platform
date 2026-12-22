package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TempPermissionRepository extends JpaRepository<TempPermission, UUID> {
	List<TempPermission> findByInstanceIdOrderByExpiresAtDesc(UUID instanceId);
}
