package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CatalogRecordProducerRepository extends JpaRepository<CatalogRecordProducer, UUID> {
}
