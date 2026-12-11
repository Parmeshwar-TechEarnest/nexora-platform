package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface FieldChoiceRepository extends JpaRepository<FieldChoice, UUID> {

	@Query("select choice from FieldChoice choice where choice.field.id in :fieldIds order by choice.position asc")
	List<FieldChoice> findForFields(Collection<UUID> fieldIds);

}
