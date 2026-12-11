package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UpdateSetRepository extends JpaRepository<UpdateSet, UUID> {

	List<UpdateSet> findByClient_IdOrderByCreatedAtAsc(UUID clientId);

}
