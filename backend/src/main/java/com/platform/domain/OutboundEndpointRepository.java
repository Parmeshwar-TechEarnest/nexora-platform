package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboundEndpointRepository extends JpaRepository<OutboundEndpoint, UUID> {

	List<OutboundEndpoint> findByInstanceIdOrderByNameAsc(UUID instanceId);

	boolean existsByInstanceIdAndNameIgnoreCase(UUID instanceId, String name);

	long countByInstanceId(UUID instanceId);

	Optional<OutboundEndpoint> findByIdAndInstanceId(UUID id, UUID instanceId);

}
