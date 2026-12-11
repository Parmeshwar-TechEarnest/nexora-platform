package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface FormFieldRepository extends JpaRepository<FormField, UUID> {

	List<FormField> findBySectionIdOrderByPositionAsc(UUID sectionId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("delete from FormField link where link.section.form.id = :formId")
	void deleteForForm(UUID formId);

}
