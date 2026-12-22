package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VtbBoardRepository extends JpaRepository<VtbBoard, UUID> {

	List<VtbBoard> findByInstanceIdOrderByUpdatedAtDesc(UUID instanceId);

	Optional<VtbBoard> findByIdAndInstanceId(UUID id, UUID instanceId);
}
