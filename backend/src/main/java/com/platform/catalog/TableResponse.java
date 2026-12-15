package com.platform.catalog;

import com.platform.domain.FieldType;
import com.platform.domain.JournalKind;
import com.platform.domain.ReferenceTarget;

import java.util.List;
import java.util.UUID;

public record TableResponse(
		UUID id,
		String name,
		String label,
		String applicationName,
		UUID extendsTableId,
		String extendsTableLabel,
		String storageName,
		boolean extendsTask,
		String numberPrefix,
		List<String> groups,
		List<FieldResponse> fields
) {

	public record FieldResponse(
			String name,
			String label,
			FieldType type,
			boolean required,
			List<String> choices,
			UUID referenceTableId,
			String referenceTableLabel,
			JournalKind journalKind,
			ReferenceTarget referenceTarget,
			boolean inherited,
			String helpText
	) {
	}

}
