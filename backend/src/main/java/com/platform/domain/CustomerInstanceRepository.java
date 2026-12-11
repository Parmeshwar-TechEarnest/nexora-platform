package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CustomerInstanceRepository extends JpaRepository<CustomerInstance, UUID> {

	Optional<CustomerInstance> findBySlug(String slug);

	@org.springframework.data.jpa.repository.Query("""
			select instance from CustomerInstance instance
			left join fetch instance.client
			order by instance.createdAt desc
			""")
	java.util.List<CustomerInstance> findAllWithClient();

}
