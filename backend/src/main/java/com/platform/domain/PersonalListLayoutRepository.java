package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PersonalListLayoutRepository extends JpaRepository<PersonalListLayout, UUID> {

	Optional<PersonalListLayout> findByUserIdAndTable_Id(UUID userId, UUID tableId);

	void deleteByUserIdAndTable_Id(UUID userId, UUID tableId);

}
