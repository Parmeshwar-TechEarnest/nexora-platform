package com.platform.applications;

import com.platform.domain.FieldType;
import com.platform.domain.JournalKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record PublishPackageRequest(
		@NotBlank @Size(max = 50) String code,
		@NotBlank @Size(max = 200) String name,
		@NotBlank @Size(max = 500) String description,
		@NotEmpty @Valid List<TableSpec> tables,
		@Valid List<RoleSpec> roles,
		@Valid List<ItemSpec> catalogItems,
		@Valid List<FlowSpec> flows,
		@Valid List<NotificationSpec> notifications,
		@Valid List<SlaSpec> slas,
		@Valid List<CatalogSpec> catalogs,
		@Valid List<BusinessRuleSpec> businessRules,
		@Size(max = 20) String releaseTrack
) {

	public PublishPackageRequest(
			String code,
			String name,
			String description,
			List<TableSpec> tables,
			List<RoleSpec> roles,
			List<ItemSpec> catalogItems,
			List<FlowSpec> flows,
			List<NotificationSpec> notifications,
			List<SlaSpec> slas,
			List<CatalogSpec> catalogs,
			List<BusinessRuleSpec> businessRules
	) {
		this(code, name, description, tables, roles, catalogItems, flows, notifications, slas, catalogs, businessRules, null);
	}

	public record TableSpec(
			@NotBlank @Size(max = 200) String label,
			boolean extendsTask,
			String numberPrefix,
			@NotBlank @Size(max = 200) String groupName,
			@NotEmpty @Valid List<FieldSpec> fields,
			@NotEmpty @Valid List<SectionSpec> form,
			@NotNull @Valid ListSpec list,
			@Valid List<RuleSpec> access,
			@Valid List<RelatedSpec> related
	) {
	}

	public record RelatedSpec(
			@NotBlank @Size(max = 200) String label,
			@NotBlank @Size(max = 200) String relatedTable,
			@NotBlank @Size(max = 200) String referenceField
	) {
	}

	public record FieldSpec(
			@NotBlank @Size(max = 200) String label,
			@NotNull FieldType type,
			boolean required,
			List<String> choices,
			JournalKind journalKind,
			@Size(max = 200) String referenceTable
	) {
	}

	public record SectionSpec(
			@NotBlank @Size(max = 200) String name,
			@NotEmpty List<String> fields
	) {
	}

	public record ListSpec(
			@NotEmpty List<String> columns,
			@NotBlank String sortField,
			@NotBlank String sortDirection
	) {
	}

	public record RuleSpec(
			@NotNull com.platform.domain.AccessOperation operation,
			@NotNull com.platform.domain.AccessDecision decision,
			@NotNull com.platform.domain.AccessSubject subjectKind,
			String roleName,
			String groupName,
			String fieldLabel,
			com.platform.domain.RowCondition rowCondition
	) {
	}

	public record RoleSpec(
			@NotBlank @Size(max = 50) String code,
			@NotBlank @Size(max = 200) String name
	) {
	}

	public record ItemSpec(
			@NotBlank @Size(max = 200) String name,
			@Size(max = 500) String detail
	) {
	}

	public record BusinessRuleSpec(
			@NotBlank @Size(max = 200) String name,
			@NotBlank @Size(max = 200) String table,
			String conditionField,
			String conditionValue,
			String setField,
			String setValue,
			@Size(max = 500) String rejectMessage,
			String uniqueField
	) {
	}

	public record FlowSpec(
			@NotBlank @Size(max = 200) String name,
			@Size(max = 500) String detail,
			String table,
			String when,
			@Valid List<StepSpec> steps,
			String conditionField,
			String conditionValue
	) {
	}

	public record StepSpec(
			@NotBlank String action,
			String approverField,
			String taskTable,
			String shortDescription,
			String assignmentGroup,
			String notification,
			String recipientField,
			String matchField,
			String matchFrom,
			String whenField,
			String whenValue,
			Boolean createIfMissing,
			Boolean updateExisting,
			@Valid List<Assignment> assignments
	) {
	}

	public record Assignment(
			@NotBlank String field,
			String value
	) {
	}

	public record NotificationSpec(
			@NotBlank @Size(max = 200) String name,
			@Size(max = 500) String detail,
			@Size(max = 200) String subject,
			@Size(max = 2000) String body
	) {
	}

	public record SlaSpec(
			@NotBlank @Size(max = 200) String name,
			@Size(max = 500) String detail,
			String table,
			String startField,
			String startValue,
			String pauseField,
			String pauseValue,
			Integer durationMinutes,
			String schedule
	) {
	}

	public record CatalogSpec(
			@NotBlank @Size(max = 200) String name,
			@NotEmpty @Valid List<CatalogItemSpec> items
	) {
	}

	public record CatalogItemSpec(
			@NotBlank @Size(max = 200) String name,
			@Size(max = 500) String detail,
			@Valid List<QuestionSpec> questions,
			@Valid List<FulfillmentSpec> fulfillment,
			@Size(max = 80) String topic
	) {
		public CatalogItemSpec(String name, String detail, List<QuestionSpec> questions, List<FulfillmentSpec> fulfillment) {
			this(name, detail, questions, fulfillment, null);
		}
	}

	public record QuestionSpec(
			@NotBlank @Size(max = 200) String label,
			@NotNull com.platform.domain.FieldType type,
			boolean required,
			List<String> choices,
			@Size(max = 200) String referenceTable
	) {
		public QuestionSpec(String label, com.platform.domain.FieldType type, boolean required, List<String> choices) {
			this(label, type, required, choices, null);
		}
	}

	public record FulfillmentSpec(
			@NotBlank @Size(max = 200) String shortDescription,
			@NotBlank @Size(max = 200) String assignmentGroup,
			@Size(max = 200) String targetTable
	) {
		public FulfillmentSpec(String shortDescription, String assignmentGroup) {
			this(shortDescription, assignmentGroup, null);
		}
	}

}
