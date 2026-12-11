package com.platform.updates;

import com.platform.applications.PackageDocument;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;
import com.platform.domain.JournalKind;
import com.platform.domain.RowCondition;

import java.util.List;

public final class UpdatePayloads {

	private UpdatePayloads() {
	}

	public record DictionaryChange(
			String applicationName,
			String label,
			boolean extendsTask,
			String numberPrefix,
			String groupName,
			List<FieldChange> fields
	) {
	}

	public record FieldChange(
			String label,
			FieldType type,
			boolean required,
			List<String> choices,
			JournalKind journalKind
	) {
	}

	public record AccessChange(
			AccessOperation operation,
			AccessDecision decision,
			AccessSubject subjectKind,
			String roleName,
			String groupName,
			String fieldName,
			RowCondition rowCondition,
			List<com.platform.conditions.Condition> conditions
	) {
	}

	public record FlowChange(
			String applicationCode,
			PackageDocument.FlowSpec flow,
			List<PackageDocument.NotificationSpec> notifications
	) {
	}

	public record CatalogChange(
			String applicationCode,
			PackageDocument.CatalogSpec catalog
	) {
	}

	public record PropertyChange(String name, String value, String description) {
	}

}
