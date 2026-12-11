package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ClientAccountRepository extends JpaRepository<ClientAccount, UUID> {
}
