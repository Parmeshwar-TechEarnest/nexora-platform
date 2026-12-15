package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CatalogClientScriptRepository extends JpaRepository<CatalogClientScript, UUID> {

	List<CatalogClientScript> findByItemIdOrderByCreatedAtAsc(UUID itemId);

}
