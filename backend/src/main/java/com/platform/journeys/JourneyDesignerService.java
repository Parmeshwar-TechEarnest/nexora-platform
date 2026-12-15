package com.platform.journeys;

import com.platform.applications.ModuleAccess;
import com.platform.applications.PackageDocument;
import com.platform.auth.PlatformPrincipal;
import com.platform.domain.BehaviorDefinition;
import com.platform.domain.BehaviorDefinitionRepository;
import com.platform.domain.BehaviorKind;
import com.platform.domain.FlowRun;
import com.platform.domain.FlowRunRepository;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import com.platform.updates.UpdateSetResponse;
import com.platform.updates.UpdateSetService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class JourneyDesignerService {

	private static final Set<String> JOURNEY_NAMES = Set.of("Hire", "Transfer", "Leave", "Offboarding");
	private static final String LIFECYCLE = "Lifecycle event";

	private final ModuleAccess moduleAccess;
	private final BehaviorDefinitionRepository definitions;
	private final FlowRunRepository runRepository;
	private final RecordService recordService;
	private final UpdateSetService updateSetService;
	private final JsonMapper json = JsonMapper.builder().build();

	public JourneyDesignerService(
			ModuleAccess moduleAccess,
			BehaviorDefinitionRepository definitions,
			FlowRunRepository runRepository,
			RecordService recordService,
			UpdateSetService updateSetService
	) {
		this.moduleAccess = moduleAccess;
		this.definitions = definitions;
		this.runRepository = runRepository;
		this.recordService = recordService;
		this.updateSetService = updateSetService;
	}

	@Transactional(readOnly = true)
	public List<JourneyResponse> list(PlatformPrincipal principal) {
		moduleAccess.require(principal, "HRSD");
		requireViewer(principal);
		List<JourneyResponse> journeys = new ArrayList<>();
		for (BehaviorDefinition definition : definitions.findByInstanceIdAndKindOrderByNameAsc(
				principal.getInstanceId(),
				BehaviorKind.FLOW
		)) {
			JourneyResponse journey = toJourney(definition);
			if (journey != null) {
				journeys.add(journey);
			}
		}
		journeys.sort(Comparator.comparing(JourneyResponse::name, String.CASE_INSENSITIVE_ORDER));
		return journeys;
	}

	@Transactional(readOnly = true)
	public List<JourneyRunSummaryResponse> listRuns(PlatformPrincipal principal, UUID journeyId) {
		moduleAccess.require(principal, "HRSD");
		requireViewer(principal);
		BehaviorDefinition definition = requireJourneyDefinition(principal, journeyId);
		List<JourneyRunSummaryResponse> runs = new ArrayList<>();
		for (FlowRun run : runRepository.findByInstance_IdAndDefinition_IdOrderByStartedAtDesc(
				principal.getInstanceId(),
				definition.getId()
		)) {
			runs.add(new JourneyRunSummaryResponse(
					run.getId(),
					run.getRecordId(),
					recordLabel(principal, run),
					run.getStatus(),
					run.getNextStep(),
					run.getStartedAt()
			));
		}
		return runs;
	}

	@Transactional
	public JourneyExportResponse export(PlatformPrincipal principal, UUID journeyId, ExportJourneyRequest request) {
		moduleAccess.require(principal, "HRSD");
		requireEditor(principal);
		BehaviorDefinition definition = requireJourneyDefinition(principal, journeyId);
		JourneyResponse journey = toJourney(definition);
		if (journey == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a lifecycle journey");
		}
		String setName = request == null ? null : request.name();
		if (setName == null || setName.isBlank()) {
			setName = "Journey " + journey.name() + " " + LocalTime.now().format(DateTimeFormatter.ofPattern("HHmmss"));
		}
		UUID updateSetId = request == null ? null : request.updateSetId();
		UpdateSetResponse set = updateSetService.captureFlow(principal, updateSetId, setName, definition);
		return new JourneyExportResponse(
				journey.id(),
				journey.name(),
				journey.steps().size(),
				set.id(),
				set.name(),
				set.changes()
		);
	}

	@Transactional
	public JourneyResponse saveSteps(PlatformPrincipal principal, UUID journeyId, SaveJourneyStepsRequest request) {
		moduleAccess.require(principal, "HRSD");
		requireEditor(principal);
		BehaviorDefinition definition = requireJourneyDefinition(principal, journeyId);
		PackageDocument.FlowSpec current;
		try {
			current = json.readValue(definition.getDetail(), PackageDocument.FlowSpec.class);
		} catch (RuntimeException failure) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Journey flow could not be read");
		}
		if (current == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Journey flow is empty");
		}
		List<PackageDocument.StepSpec> steps = normalizeSteps(request == null ? null : request.steps());
		PackageDocument.FlowSpec updated = new PackageDocument.FlowSpec(
				current.name(),
				current.detail(),
				current.table(),
				current.when(),
				steps,
				current.conditionField(),
				current.conditionValue()
		);
		try {
			definition.setDetail(json.writeValueAsString(updated));
		} catch (RuntimeException failure) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Journey flow could not be saved");
		}
		definitions.save(definition);
		JourneyResponse journey = toJourney(definition);
		if (journey == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Saved journey is not a lifecycle journey");
		}
		return journey;
	}

	@Transactional(readOnly = true)
	public JourneyRunOverlayResponse overlay(PlatformPrincipal principal, UUID runId) {
		moduleAccess.require(principal, "HRSD");
		requireViewer(principal);
		FlowRun run = runRepository.findByIdAndInstance_Id(runId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Flow run not found"));
		BehaviorDefinition definition = run.getDefinition();
		JourneyResponse journey = toJourney(definition);
		if (journey == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This run is not a lifecycle journey");
		}
		List<JourneyRunStepStateResponse> steps = new ArrayList<>();
		for (JourneyStepResponse step : journey.steps()) {
			steps.add(new JourneyRunStepStateResponse(
					step.index(),
					step.action(),
					step.label(),
					stateOf(run.getStatus(), run.getNextStep(), step.index(), journey.steps().size())
			));
		}
		return new JourneyRunOverlayResponse(
				run.getId(),
				journey.id(),
				journey.name(),
				run.getRecordId(),
				recordLabel(principal, run),
				run.getStatus(),
				run.getNextStep(),
				run.getStartedAt(),
				steps
		);
	}

	static String stateOf(String status, int nextStep, int index, int stepCount) {
		String normalized = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
		if ("COMPLETED".equals(normalized)) {
			return "DONE";
		}
		if ("WAITING".equals(normalized)) {
			int waitingIndex = Math.max(0, nextStep - 1);
			if (index < waitingIndex) {
				return "DONE";
			}
			if (index == waitingIndex) {
				return "WAITING";
			}
			return "PENDING";
		}
		if (index < nextStep) {
			return "DONE";
		}
		if (index == nextStep && nextStep < stepCount) {
			return "ACTIVE";
		}
		return "PENDING";
	}

	private String recordLabel(PlatformPrincipal principal, FlowRun run) {
		try {
			RecordResponse record = recordService.get(principal, run.getTableId(), run.getRecordId());
			String number = text(record.values().get("number"));
			String event = text(record.values().get("event"));
			String summary = text(record.values().get("short_description"));
			if (!number.isBlank() && !event.isBlank()) {
				return number + " · " + event;
			}
			if (!number.isBlank() && !summary.isBlank()) {
				return number + " · " + summary;
			}
			if (!summary.isBlank()) {
				return summary;
			}
			if (!event.isBlank()) {
				return event;
			}
			return run.getRecordId().toString();
		} catch (RuntimeException ignored) {
			return run.getRecordId().toString();
		}
	}

	private BehaviorDefinition requireJourneyDefinition(PlatformPrincipal principal, UUID journeyId) {
		BehaviorDefinition definition = definitions.findById(journeyId)
				.filter(item -> item.getInstance().getId().equals(principal.getInstanceId()))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Journey not found"));
		if (toJourney(definition) == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a lifecycle journey");
		}
		return definition;
	}

	private JourneyResponse toJourney(BehaviorDefinition definition) {
		PackageDocument.FlowSpec flow;
		try {
			flow = json.readValue(definition.getDetail(), PackageDocument.FlowSpec.class);
		} catch (RuntimeException failure) {
			return null;
		}
		if (flow == null) {
			return null;
		}
		boolean lifecycleTable = LIFECYCLE.equalsIgnoreCase(text(flow.table()));
		boolean knownName = JOURNEY_NAMES.contains(text(flow.name()).isBlank() ? definition.getName() : text(flow.name()));
		if (!lifecycleTable && !knownName) {
			return null;
		}
		String name = text(flow.name()).isBlank() ? definition.getName() : text(flow.name());
		List<PackageDocument.StepSpec> steps = flow.steps() == null ? List.of() : flow.steps();
		List<JourneyStepResponse> nodes = new ArrayList<>();
		for (int index = 0; index < steps.size(); index += 1) {
			nodes.add(toStep(index, steps.get(index)));
		}
		return new JourneyResponse(
				definition.getId(),
				name,
				text(flow.detail()),
				text(flow.table()),
				text(flow.when()),
				text(flow.conditionField()),
				text(flow.conditionValue()),
				definition.getApplicationCode(),
				nodes
		);
	}

	private JourneyStepResponse toStep(int index, PackageDocument.StepSpec step) {
		String action = text(step.action()).toUpperCase(Locale.ROOT);
		List<JourneyAssignmentResponse> assignmentRows = assignmentRows(step);
		String label;
		String detail;
		switch (action) {
			case "APPROVAL" -> {
				label = "Ask " + (text(step.approverField()).isBlank() ? "approver" : text(step.approverField()));
				detail = "Wait for approval";
			}
			case "TASK" -> {
				label = text(step.shortDescription()).isBlank() ? "Create task" : text(step.shortDescription());
				detail = text(step.assignmentGroup()).isBlank()
						? text(step.taskTable())
						: text(step.taskTable()) + " → " + text(step.assignmentGroup());
			}
			case "NOTIFY" -> {
				label = text(step.notification()).isBlank() ? "Send notification" : text(step.notification());
				detail = text(step.recipientField());
			}
			case "SET" -> {
				label = text(step.taskTable()).isBlank() ? "Set fields" : "Update " + text(step.taskTable());
				detail = assignmentSummary(step);
			}
			default -> {
				label = action.isBlank() ? "Step" : action;
				detail = assignmentSummary(step);
			}
		}
		return new JourneyStepResponse(
				index,
				action.isBlank() ? "STEP" : action,
				label,
				detail,
				text(step.approverField()),
				text(step.taskTable()),
				text(step.shortDescription()),
				text(step.assignmentGroup()),
				text(step.notification()),
				text(step.recipientField()),
				text(step.matchField()),
				text(step.matchFrom()),
				text(step.whenField()),
				text(step.whenValue()),
				step.createIfMissing(),
				step.updateExisting(),
				assignmentRows
		);
	}

	private List<PackageDocument.StepSpec> normalizeSteps(List<JourneyStepWriteRequest> requested) {
		if (requested == null || requested.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add at least one journey step");
		}
		if (requested.size() > 40) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Journey is limited to 40 steps");
		}
		List<PackageDocument.StepSpec> steps = new ArrayList<>();
		for (JourneyStepWriteRequest item : requested) {
			steps.add(toSpec(item));
		}
		return steps;
	}

	private PackageDocument.StepSpec toSpec(JourneyStepWriteRequest item) {
		if (item == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Step is required");
		}
		String action = text(item.action()).toUpperCase(Locale.ROOT);
		if (action.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a step action");
		}
		return switch (action) {
			case "APPROVAL" -> {
				if (text(item.approverField()).isBlank()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an approver field");
				}
				yield new PackageDocument.StepSpec(
						"APPROVAL",
						text(item.approverField()),
						null,
						null,
						null,
						null,
						null,
						null,
						null,
						null,
						null,
						null,
						null,
						null
				);
			}
			case "TASK" -> {
				if (text(item.shortDescription()).isBlank()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a task description");
				}
				String taskTable = text(item.taskTable()).isBlank() ? "HR case" : text(item.taskTable());
				String group = text(item.assignmentGroup()).isBlank() ? "HR General" : text(item.assignmentGroup());
				yield new PackageDocument.StepSpec(
						"TASK",
						null,
						taskTable,
						text(item.shortDescription()),
						group,
						null,
						null,
						null,
						null,
						null,
						null,
						null,
						null,
						null
				);
			}
			case "SET" -> {
				if (text(item.taskTable()).isBlank()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a table to update");
				}
				List<PackageDocument.Assignment> assignments = new ArrayList<>();
				if (item.assignments() != null) {
					for (JourneyAssignmentResponse assignment : item.assignments()) {
						if (assignment == null) {
							continue;
						}
						if (text(assignment.field()).isBlank() || text(assignment.value()).isBlank()) {
							throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Set steps need field and value");
						}
						assignments.add(new PackageDocument.Assignment(text(assignment.field()), text(assignment.value())));
					}
				}
				if (assignments.isEmpty() && text(item.matchField()).isBlank()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Set steps need at least one field assignment");
				}
				yield new PackageDocument.StepSpec(
						"SET",
						null,
						text(item.taskTable()),
						null,
						null,
						null,
						null,
						blankToNull(item.matchField()),
						blankToNull(item.matchFrom()),
						blankToNull(item.whenField()),
						blankToNull(item.whenValue()),
						item.createIfMissing(),
						item.updateExisting(),
						assignments.isEmpty() ? null : assignments
				);
			}
			case "NOTIFY" -> {
				if (text(item.notification()).isBlank()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a notification");
				}
				yield new PackageDocument.StepSpec(
						"NOTIFY",
						null,
						null,
						null,
						null,
						text(item.notification()),
						blankToNull(item.recipientField()),
						null,
						null,
						null,
						null,
						null,
						null,
						null
				);
			}
			default -> throw new ResponseStatusException(
					HttpStatus.BAD_REQUEST,
					"Supported steps are APPROVAL, TASK, SET, and NOTIFY"
			);
		};
	}

	private static List<JourneyAssignmentResponse> assignmentRows(PackageDocument.StepSpec step) {
		if (step.assignments() == null || step.assignments().isEmpty()) {
			return List.of();
		}
		List<JourneyAssignmentResponse> rows = new ArrayList<>();
		for (PackageDocument.Assignment assignment : step.assignments()) {
			rows.add(new JourneyAssignmentResponse(text(assignment.field()), text(assignment.value())));
		}
		return rows;
	}

	private static String assignmentSummary(PackageDocument.StepSpec step) {
		if (step.assignments() == null || step.assignments().isEmpty()) {
			if (!text(step.matchField()).isBlank()) {
				return text(step.matchField()) + " ← " + text(step.matchFrom());
			}
			return "";
		}
		StringBuilder builder = new StringBuilder();
		for (PackageDocument.Assignment assignment : step.assignments()) {
			if (builder.length() > 0) {
				builder.append("; ");
			}
			builder.append(text(assignment.field())).append(" = ").append(text(assignment.value()));
		}
		return builder.toString();
	}

	private void requireViewer(PlatformPrincipal principal) {
		if (principal.getRoles() == null) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only HR staff can open journeys");
		}
		if (principal.getRoles().contains("ADMIN") || principal.getRoles().contains("HR_AGENT")) {
			return;
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only HR staff can open journeys");
	}

	private void requireEditor(PlatformPrincipal principal) {
		if (principal.getRoles() == null || !principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only admins can edit journeys");
		}
	}

	private static String blankToNull(String value) {
		String trimmed = text(value);
		return trimmed.isBlank() ? null : trimmed;
	}

	private static String text(String value) {
		return value == null ? "" : value.trim();
	}

}
