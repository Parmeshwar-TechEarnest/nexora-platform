package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ClientScriptRepository extends JpaRepository<ClientScript, UUID> {

	List<ClientScript> findByTableIdOrderByCreatedAtAsc(UUID tableId);

}
