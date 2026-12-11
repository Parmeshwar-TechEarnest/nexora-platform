package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PackageArtifactRepository extends JpaRepository<PackageArtifact, UUID> {

	List<PackageArtifact> findByInstanceIdAndApplicationCodeOrderByCreatedAtAsc(UUID instanceId, String applicationCode);

	boolean existsByInstanceIdAndApplicationCodeAndKindAndName(
			UUID instanceId,
			String applicationCode,
			ArtifactKind kind,
			String name
	);

}
