package com.platform.catalog;

import com.platform.domain.FieldType;
import com.platform.domain.JournalKind;
import com.platform.domain.ReferenceTarget;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record CreateTableRequest(
		@NotBlank String applicationName,
		@NotBlank String label,
		@NotBlank String groupName,
		UUID extendsTableId,
		String numberPrefix,
		@NotEmpty List<@Valid FieldRequest> fields
) {

	public record FieldRequest(
			@NotBlank String label,
			@NotNull FieldType type,
			boolean required,
			List<String> choices,
			UUID referenceTableId,
			JournalKind journalKind,
			ReferenceTarget referenceTarget,
			String helpText
	) {

		public FieldRequest(
				String label,
				FieldType type,
				boolean required,
				List<String> choices,
				UUID referenceTableId,
				JournalKind journalKind,
				ReferenceTarget referenceTarget
		) {
			this(label, type, required, choices, referenceTableId, journalKind, referenceTarget, null);
		}

	}

}
