package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UiPolicyRepository extends JpaRepository<UiPolicy, UUID> {

	List<UiPolicy> findByTableIdOrderByCreatedAtAsc(UUID tableId);

}
