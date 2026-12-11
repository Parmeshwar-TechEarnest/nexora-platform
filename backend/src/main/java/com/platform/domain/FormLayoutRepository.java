package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface FormLayoutRepository extends JpaRepository<FormLayout, UUID> {

	Optional<FormLayout> findByTableId(UUID tableId);

}
