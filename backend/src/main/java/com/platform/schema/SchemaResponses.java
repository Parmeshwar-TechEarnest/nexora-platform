package com.platform.schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SchemaResponses {

	private SchemaResponses() {
	}

	public record SchemaMapResponse(
			List<SchemaNode> nodes,
			List<SchemaEdge> edges
	) {
	}

	public record SchemaNode(
			UUID id,
			String label,
			boolean extendsTask,
			int fieldCount
	) {
	}

	public record SchemaEdge(
			UUID fromTableId,
			String fromLabel,
			String fieldName,
			String kind,
			String targetLabel
	) {
	}

	public record DictionaryOverrideResponse(
			UUID id,
			UUID tableId,
			String fieldName,
			String overrideLabel,
			String defaultValue,
			boolean mandatory,
			boolean readOnly,
			Instant updatedAt
	) {
	}

	public record FieldDependencyResponse(
			UUID id,
			UUID tableId,
			String controllerField,
			String controllerValue,
			String dependentField,
			String allowedValues,
			Instant createdAt
	) {
	}
}
