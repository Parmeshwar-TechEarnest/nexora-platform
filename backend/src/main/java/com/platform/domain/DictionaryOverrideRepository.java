package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DictionaryOverrideRepository extends JpaRepository<DictionaryOverride, UUID> {

	List<DictionaryOverride> findByInstanceIdAndTableIdOrderByFieldNameAsc(UUID instanceId, UUID tableId);
}
