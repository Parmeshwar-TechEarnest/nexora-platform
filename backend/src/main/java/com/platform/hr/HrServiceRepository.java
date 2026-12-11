package com.platform.hr;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface HrServiceRepository extends JpaRepository<HrService, UUID> {

	java.util.List<HrService> findByInstanceIdOrderByNameAsc(UUID instanceId);

	Optional<HrService> findByInstanceIdAndCode(UUID instanceId, String code);

}
