package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OutboundCallRepository extends JpaRepository<OutboundCall, UUID> {

	List<OutboundCall> findByInstanceIdOrderByCalledAtDesc(UUID instanceId);

}
