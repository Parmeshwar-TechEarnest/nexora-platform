package com.platform.applications;

import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;
import com.platform.domain.JournalKind;
import com.platform.domain.RowCondition;

import java.util.List;

public record PackageDocument(
		List<TableSpec> tables,
		List<RoleSpec> roles,
		List<ItemSpec> catalogItems,
		List<FlowSpec> flows,
		List<NotificationSpec> notifications,
		List<SlaSpec> slas,
		List<CatalogSpec> catalogs,
		List<BusinessRuleSpec> businessRules
) {

	public record TableSpec(
			String label,
			boolean extendsTask,
			String numberPrefix,
			String groupName,
			List<FieldSpec> fields,
			List<SectionSpec> form,
			ListSpec list,
			List<RuleSpec> access,
			List<RelatedSpec> related
	) {
	}

	public record RelatedSpec(String label, String relatedTable, String referenceField) {
	}

	public record FieldSpec(
			String label,
			FieldType type,
			boolean required,
			List<String> choices,
			JournalKind journalKind,
			String referenceTable
	) {
	}

	public record SectionSpec(String name, List<String> fields) {
	}

	public record ListSpec(List<String> columns, String sortField, String sortDirection) {
	}

	public record RuleSpec(
			AccessOperation operation,
			AccessDecision decision,
			AccessSubject subjectKind,
			String roleName,
			String groupName,
			String fieldLabel,
			RowCondition rowCondition
	) {
	}

	public record RoleSpec(String code, String name) {
	}

	public record ItemSpec(String name, String detail) {
	}

	public record BusinessRuleSpec(
			String name,
			String table,
			String conditionField,
			String conditionValue,
			String setField,
			String setValue,
			String rejectMessage,
			String uniqueField
	) {
	}

	public record FlowSpec(
			String name,
			String detail,
			String table,
			String when,
			List<StepSpec> steps,
			String conditionField,
			String conditionValue
	) {
	}

	public record StepSpec(
			String action,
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
			List<Assignment> assignments,
			String subflow
	) {
		public StepSpec(
				String action,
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
				List<Assignment> assignments
		) {
			this(
					action,
					approverField,
					taskTable,
					shortDescription,
					assignmentGroup,
					notification,
					recipientField,
					matchField,
					matchFrom,
					whenField,
					whenValue,
					createIfMissing,
					updateExisting,
					assignments,
					null
			);
		}
	}

	public record Assignment(String field, String value) {
	}

	public record NotificationSpec(String name, String detail, String subject, String body) {
	}

	public record SlaSpec(
			String name,
			String detail,
			String table,
			String startField,
			String startValue,
			String pauseField,
			String pauseValue,
			Integer durationMinutes,
			String schedule
	) {
	}

	public record CatalogSpec(String name, List<CatalogItemSpec> items) {
	}

	public record CatalogItemSpec(
			String name,
			String detail,
			List<QuestionSpec> questions,
			List<FulfillmentSpec> fulfillment,
			String topic
	) {
		public CatalogItemSpec(String name, String detail, List<QuestionSpec> questions, List<FulfillmentSpec> fulfillment) {
			this(name, detail, questions, fulfillment, null);
		}
	}

	public record QuestionSpec(String label, FieldType type, boolean required, List<String> choices, String referenceTable) {
		public QuestionSpec(String label, FieldType type, boolean required, List<String> choices) {
			this(label, type, required, choices, null);
		}
	}

	public record FulfillmentSpec(String shortDescription, String assignmentGroup, String targetTable) {
		public FulfillmentSpec(String shortDescription, String assignmentGroup) {
			this(shortDescription, assignmentGroup, null);
		}
	}

}
