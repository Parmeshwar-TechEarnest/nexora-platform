package com.platform.flows;

import java.util.List;
import java.time.Instant;
import java.util.UUID;

public final class FlowResponses {

	private FlowResponses() {
	}

	public record FlowResponse(
			UUID id,
			String name,
			String detail,
			String table,
			String when,
			String conditionField,
			String conditionValue,
			String applicationCode,
			List<FlowStepResponse> steps
	) {
	}

	public record FlowStepResponse(
			int index,
			String action,
			String label,
			String detail,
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
			List<FlowAssignment> assignments,
			String subflow
	) {
	}

	public record FlowAssignment(String field, String value) {
	}

	public record TriggerRunResponse(int started) {
	}

	public record InboundEmailResponse(UUID tableId, String table, UUID recordId, String number) {
	}

	public record NotificationTemplate(
			String name,
			String detail,
			String subject,
			String body,
			String applicationCode
	) {
	}

	public record SlaTemplate(
			String name,
			String detail,
			String table,
			String startField,
			String startValue,
			String pauseField,
			String pauseValue,
			Integer durationMinutes,
			String schedule,
			String applicationCode
	) {
	}

	public record FlowTestRunResponse(
			UUID flowId,
			String flowName,
			String table,
			UUID recordId,
			String status,
			String message,
			Instant testedAt,
			List<FlowTestStepResponse> steps
	) {
	}

	public record FlowTestStepResponse(
			int index,
			String action,
			String status,
			String detail,
			String error
	) {
	}

	public record FlowErrorResponse(
			UUID id,
			UUID tableId,
			UUID recordId,
			int stepIndex,
			String action,
			String message,
			Instant createdAt
	) {
	}

}
