package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ImpersonationAuditRepository extends JpaRepository<ImpersonationAudit, UUID> {
	List<ImpersonationAudit> findTop50ByInstanceIdOrderByStartedAtDesc(UUID instanceId);
}
