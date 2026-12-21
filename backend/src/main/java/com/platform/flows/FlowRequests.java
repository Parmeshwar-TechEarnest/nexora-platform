package com.platform.flows;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public final class FlowRequests {

	private FlowRequests() {
	}

	public record SaveFlowRequest(
			UUID id,
			@NotBlank String name,
			String detail,
			@NotBlank String table,
			@NotBlank String when,
			String conditionField,
			String conditionValue,
			@NotEmpty @Valid List<StepWrite> steps,
			@Valid List<NotificationWrite> notifications,
			@Valid List<SlaWrite> slas
	) {
	}

	public record StepWrite(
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
			List<AssignmentWrite> assignments,
			String subflow
	) {
	}

	public record AssignmentWrite(String field, String value) {
	}

	public record NotificationWrite(
			@NotBlank String name,
			String detail,
			@NotBlank String subject,
			String body
	) {
	}

	public record SlaWrite(
			@NotBlank String name,
			String detail,
			@NotBlank String table,
			@NotBlank String startField,
			String startValue,
			String pauseField,
			String pauseValue,
			Integer durationMinutes,
			String schedule
	) {
	}

	public record InboundEmailRequest(
			String from,
			String subject,
			String body,
			String table
	) {
	}

	public record TestRunRequest(@NotNull UUID recordId) {
	}

}
