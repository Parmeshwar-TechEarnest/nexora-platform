package com.platform.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface FormSectionRepository extends JpaRepository<FormSection, UUID> {

	List<FormSection> findByFormIdOrderByPositionAsc(UUID formId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("delete from FormSection section where section.form.id = :formId")
	void deleteForForm(UUID formId);

}
