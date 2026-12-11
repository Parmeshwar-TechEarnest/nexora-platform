package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CatalogFulfillmentRepository extends JpaRepository<CatalogFulfillment, UUID> {

	List<CatalogFulfillment> findByItemIdOrderByPositionAsc(UUID itemId);

}
