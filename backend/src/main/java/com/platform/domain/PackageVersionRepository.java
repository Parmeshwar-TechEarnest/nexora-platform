package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PackageVersionRepository extends JpaRepository<PackageVersion, UUID> {

	boolean existsByCode(String code);

	Optional<PackageVersion> findByCodeAndVersionNumber(String code, int versionNumber);

	Optional<PackageVersion> findFirstByCodeOrderByVersionNumberDesc(String code);

	List<PackageVersion> findByCodeOrderByVersionNumberAsc(String code);

	@Query("select max(version.versionNumber) from PackageVersion version where version.code = :code")
	Integer highestVersion(String code);

}
