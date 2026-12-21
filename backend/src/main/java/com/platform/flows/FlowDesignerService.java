package com.platform.flows;

import com.platform.applications.PackageDocument;
import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.catalog.Names;
import com.platform.domain.BehaviorDefinition;
import com.platform.domain.BehaviorDefinitionRepository;
import com.platform.domain.BehaviorKind;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.PlatformGroupRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class FlowDesignerService {

	private static final Set<String> ACTIONS = Set.of("APPROVAL", "NOTIFY", "TASK", "SET", "SUBFLOW");
	private static final Set<String> WHENS = Set.of(
			"AFTER_INSERT",
			"AFTER_UPDATE",
			"SUBFLOW",
			"CATALOG_SUBMIT",
			"SCHEDULE",
			"INBOUND_EMAIL"
	);

	private final JsonMapper json = JsonMapper.builder().build();
	private final BehaviorDefinitionRepository definitions;
	private final CustomerInstanceRepository instanceRepository;
	private final DataTableRepository tableRepository;
	private final CatalogService catalogService;
	private final PlatformGroupRepository groupRepository;
	private final com.platform.behavior.BehaviorService behaviorService;
	private final FlowErrorLogService flowErrorLogService;

	public FlowDesignerService(
			BehaviorDefinitionRepository definitions,
			CustomerInstanceRepository instanceRepository,
			DataTableRepository tableRepository,
			CatalogService catalogService,
			PlatformGroupRepository groupRepository,
			com.platform.behavior.BehaviorService behaviorService,
			FlowErrorLogService flowErrorLogService
	) {
		this.definitions = definitions;
		this.instanceRepository = instanceRepository;
		this.tableRepository = tableRepository;
		this.catalogService = catalogService;
		this.groupRepository = groupRepository;
		this.behaviorService = behaviorService;
		this.flowErrorLogService = flowErrorLogService;
	}

	@Transactional(readOnly = true)
	public List<FlowResponses.FlowResponse> list(PlatformPrincipal principal) {
		requireAdmin(principal);
		List<FlowResponses.FlowResponse> rows = new ArrayList<>();
		for (BehaviorDefinition definition : definitions.findByInstanceIdAndKindOrderByNameAsc(
				principal.getInstanceId(),
				BehaviorKind.FLOW
		)) {
			rows.add(toFlow(definition));
		}
		return rows;
	}

	@Transactional(readOnly = true)
	public List<FlowResponses.SlaTemplate> slas(PlatformPrincipal principal) {
		requireAdmin(principal);
		List<FlowResponses.SlaTemplate> rows = new ArrayList<>();
		for (BehaviorDefinition definition : definitions.findByInstanceIdAndKindOrderByNameAsc(
				principal.getInstanceId(),
				BehaviorKind.SLA
		)) {
			PackageDocument.SlaSpec spec = read(definition.getDetail(), PackageDocument.SlaSpec.class);
			if (spec == null) {
				continue;
			}
			rows.add(new FlowResponses.SlaTemplate(
					blank(spec.name()) ? definition.getName() : spec.name(),
					text(spec.detail()),
					text(spec.table()),
					text(spec.startField()),
					text(spec.startValue()),
					text(spec.pauseField()),
					text(spec.pauseValue()),
					spec.durationMinutes(),
					text(spec.schedule()),
					definition.getApplicationCode()
			));
		}
		return rows;
	}

	@Transactional(readOnly = true)
	public FlowResponses.FlowResponse get(PlatformPrincipal principal, UUID flowId) {
		requireAdmin(principal);
		return toFlow(requireFlow(principal, flowId));
	}

	@Transactional(readOnly = true)
	public List<FlowResponses.FlowErrorResponse> errors(PlatformPrincipal principal, UUID flowId) {
		requireAdmin(principal);
		BehaviorDefinition definition = requireFlow(principal, flowId);
		return flowErrorLogService.recent(principal.getInstanceId(), definition.getId()).stream()
				.map(log -> new FlowResponses.FlowErrorResponse(
						log.getId(),
						log.getTableId(),
						log.getRecordId(),
						log.getStepIndex(),
						log.getAction(),
						log.getErrorMessage(),
						log.getCreatedAt()
				))
				.toList();
	}

	@Transactional(readOnly = true)
	public FlowResponses.FlowTestRunResponse testRun(
			PlatformPrincipal principal,
			UUID flowId,
			FlowRequests.TestRunRequest request
	) {
		requireAdmin(principal);
		if (request == null || request.recordId() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a sample record");
		}
		return behaviorService.dryRun(principal, flowId, request.recordId());
	}

	@Transactional(readOnly = true)
	public List<FlowResponses.NotificationTemplate> notifications(PlatformPrincipal principal) {
		requireAdmin(principal);
		List<FlowResponses.NotificationTemplate> rows = new ArrayList<>();
		for (BehaviorDefinition definition : definitions.findByInstanceIdAndKindOrderByNameAsc(
				principal.getInstanceId(),
				BehaviorKind.NOTIFICATION
		)) {
			PackageDocument.NotificationSpec spec = read(definition.getDetail(), PackageDocument.NotificationSpec.class);
			if (spec == null) {
				continue;
			}
			rows.add(new FlowResponses.NotificationTemplate(
					blank(spec.name()) ? definition.getName() : spec.name(),
					text(spec.detail()),
					text(spec.subject()),
					text(spec.body()),
					definition.getApplicationCode()
			));
		}
		return rows;
	}

	@Transactional
	public FlowResponses.TriggerRunResponse runSchedule(PlatformPrincipal principal) {
		requireAdmin(principal);
		return new FlowResponses.TriggerRunResponse(behaviorService.runScheduledFlows(principal));
	}

	@Transactional
	public FlowResponses.InboundEmailResponse inboundEmail(PlatformPrincipal principal, FlowRequests.InboundEmailRequest request) {
		requireAdmin(principal);
		com.platform.behavior.BehaviorService.InboundEmailResult result = behaviorService.acceptInboundEmail(
				principal,
				request == null ? null : request.from(),
				request == null ? null : request.subject(),
				request == null ? null : request.body(),
				request == null ? null : request.table()
		);
		return new FlowResponses.InboundEmailResponse(result.tableId(), result.table(), result.recordId(), result.number());
	}

	@Transactional
	public FlowResponses.FlowResponse save(PlatformPrincipal principal, FlowRequests.SaveFlowRequest request) {
		requireAdmin(principal);
		String name = request.name().trim();
		if (name.isEmpty() || name.length() > 200) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a flow name");
		}
		DataTable table = requireTable(principal, request.table());
		String when = request.when() == null ? "" : request.when().trim().toUpperCase(Locale.ROOT);
		if (!WHENS.contains(when)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trigger is after create, after update, catalog submit, schedule, inbound email, or a callable subflow");
		}
		String conditionField = blankToNull(request.conditionField());
		String conditionValue = request.conditionValue() == null ? "" : request.conditionValue().trim();
		if (conditionField != null) {
			requireField(table, conditionField);
		}
		List<PackageDocument.StepSpec> steps = normalizeSteps(table, name, request.steps());
		String applicationCode = applicationCode(table);
		BehaviorDefinition definition;
		if (request.id() != null) {
			definition = requireFlow(principal, request.id());
			String existingCode = definition.getApplicationCode();
			definitions.findByInstanceIdAndApplicationCodeAndKindAndName(
					principal.getInstanceId(),
					existingCode,
					BehaviorKind.FLOW,
					name
			).filter(other -> !other.getId().equals(definition.getId())).ifPresent(other -> {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow named " + name + " already exists");
			});
			definition.setName(name);
			applicationCode = existingCode;
		} else {
			if (definitions.existsByInstanceIdAndApplicationCodeAndKindAndName(
					principal.getInstanceId(),
					applicationCode,
					BehaviorKind.FLOW,
					name
			)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow named " + name + " already exists");
			}
			CustomerInstance instance = instanceRepository.findById(principal.getInstanceId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
			definition = new BehaviorDefinition();
			definition.setId(UUID.randomUUID());
			definition.setInstance(instance);
			definition.setApplicationCode(applicationCode);
			definition.setKind(BehaviorKind.FLOW);
			definition.setName(name);
			definition.setCreatedAt(Instant.now());
		}
		saveNotifications(principal, applicationCode, request.notifications());
		saveSlas(principal, applicationCode, request.slas());
		PackageDocument.FlowSpec spec = new PackageDocument.FlowSpec(
				name,
				request.detail() == null ? "" : request.detail().trim(),
				table.getLabel(),
				when,
				steps,
				conditionField,
				conditionValue
		);
		try {
			definition.setDetail(json.writeValueAsString(spec));
		} catch (RuntimeException failure) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Flow could not be saved");
		}
		definitions.save(definition);
		return toFlow(definition);
	}

	private void saveNotifications(
			PlatformPrincipal principal,
			String applicationCode,
			List<FlowRequests.NotificationWrite> writes
	) {
		if (writes == null || writes.isEmpty()) {
			return;
		}
		CustomerInstance instance = instanceRepository.findById(principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		for (FlowRequests.NotificationWrite write : writes) {
			String name = write.name() == null ? "" : write.name().trim();
			String subject = write.subject() == null ? "" : write.subject().trim();
			if (name.isEmpty() || subject.isEmpty()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Notification needs a name and subject");
			}
			PackageDocument.NotificationSpec spec = new PackageDocument.NotificationSpec(
					name,
					write.detail() == null ? "" : write.detail().trim(),
					subject,
					write.body() == null ? "" : write.body().trim()
			);
			BehaviorDefinition existing = definitions.findByInstanceIdAndApplicationCodeAndKindAndName(
					principal.getInstanceId(),
					applicationCode,
					BehaviorKind.NOTIFICATION,
					name
			).orElse(null);
			if (existing == null) {
				existing = definitions.findByInstanceIdAndKindOrderByNameAsc(principal.getInstanceId(), BehaviorKind.NOTIFICATION)
						.stream()
						.filter(row -> row.getName().equalsIgnoreCase(name))
						.findFirst()
						.orElse(null);
			}
			if (existing == null) {
				existing = new BehaviorDefinition();
				existing.setId(UUID.randomUUID());
				existing.setInstance(instance);
				existing.setApplicationCode(applicationCode);
				existing.setKind(BehaviorKind.NOTIFICATION);
				existing.setName(name);
				existing.setCreatedAt(Instant.now());
			}
			try {
				existing.setDetail(json.writeValueAsString(spec));
			} catch (RuntimeException failure) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Notification could not be saved");
			}
			definitions.save(existing);
		}
	}

	private void saveSlas(
			PlatformPrincipal principal,
			String applicationCode,
			List<FlowRequests.SlaWrite> writes
	) {
		if (writes == null || writes.isEmpty()) {
			return;
		}
		CustomerInstance instance = instanceRepository.findById(principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		for (FlowRequests.SlaWrite write : writes) {
			String name = write.name() == null ? "" : write.name().trim();
			String table = write.table() == null ? "" : write.table().trim();
			String startField = write.startField() == null ? "" : write.startField().trim();
			if (name.isEmpty() || table.isEmpty() || startField.isEmpty()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "SLA needs a name, table, and start field");
			}
			PackageDocument.SlaSpec spec = new PackageDocument.SlaSpec(
					name,
					write.detail() == null ? "" : write.detail().trim(),
					table,
					startField,
					write.startValue() == null ? "" : write.startValue().trim(),
					write.pauseField() == null ? "" : write.pauseField().trim(),
					write.pauseValue() == null ? "" : write.pauseValue().trim(),
					write.durationMinutes() == null || write.durationMinutes() <= 0 ? 60 : write.durationMinutes(),
					write.schedule() == null ? "" : write.schedule().trim()
			);
			BehaviorDefinition existing = definitions.findByInstanceIdAndApplicationCodeAndKindAndName(
					principal.getInstanceId(),
					applicationCode,
					BehaviorKind.SLA,
					name
			).orElse(null);
			if (existing == null) {
				existing = definitions.findByInstanceIdAndKindOrderByNameAsc(principal.getInstanceId(), BehaviorKind.SLA)
						.stream()
						.filter(row -> row.getName().equalsIgnoreCase(name))
						.findFirst()
						.orElse(null);
			}
			if (existing == null) {
				existing = new BehaviorDefinition();
				existing.setId(UUID.randomUUID());
				existing.setInstance(instance);
				existing.setApplicationCode(applicationCode);
				existing.setKind(BehaviorKind.SLA);
				existing.setName(name);
				existing.setCreatedAt(Instant.now());
			}
			try {
				existing.setDetail(json.writeValueAsString(spec));
			} catch (RuntimeException failure) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "SLA could not be saved");
			}
			definitions.save(existing);
		}
	}

	private List<PackageDocument.StepSpec> normalizeSteps(
			DataTable table,
			String flowName,
			List<FlowRequests.StepWrite> writes
	) {
		if (writes == null || writes.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add at least one flow step");
		}
		List<PackageDocument.StepSpec> steps = new ArrayList<>();
		for (FlowRequests.StepWrite write : writes) {
			String action = write.action() == null ? "" : write.action().trim().toUpperCase(Locale.ROOT);
			if (!ACTIONS.contains(action)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow step asks for approval, creates a task, sends a notification, or sets a field");
			}
			switch (action) {
				case "APPROVAL" -> {
					String approver = blankToNull(write.approverField());
					if (approver == null) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an approver field");
					}
					requireField(table, approver);
					steps.add(new PackageDocument.StepSpec(
							"APPROVAL", approver, null, null, null, null, null, null, null, null, null, null, null, List.of()
					));
				}
				case "NOTIFY" -> {
					String notification = blankToNull(write.notification());
					String recipient = blankToNull(write.recipientField());
					if (notification == null) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a notification");
					}
					if (recipient == null) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a recipient field");
					}
					requireField(table, recipient);
					steps.add(new PackageDocument.StepSpec(
							"NOTIFY", null, null, null, null, notification, recipient, null, null, null, null, null, null, List.of()
					));
				}
				case "TASK" -> {
					String taskTable = blankToNull(write.taskTable());
					String description = blankToNull(write.shortDescription());
					String group = blankToNull(write.assignmentGroup());
					if (taskTable == null || description == null || group == null) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A task step needs a table, short description, and group");
					}
					DataTable target = requireTableByLabel(table.getApplication().getInstance().getId(), taskTable);
					if (!target.isExtendsTask()) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow task uses a table that extends Task");
					}
					if (groupRepository.findByInstanceIdAndNameIgnoreCase(target.getApplication().getInstance().getId(), group).isEmpty()) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown assignment group " + group);
					}
					steps.add(new PackageDocument.StepSpec(
							"TASK", null, target.getLabel(), description, group, null, null, null, null, null, null, null, null, List.of()
					));
				}
				case "SET" -> {
					String targetLabel = blankToNull(write.taskTable());
					if (targetLabel == null) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A set step needs a target table");
					}
					DataTable target = requireTableByLabel(table.getApplication().getInstance().getId(), targetLabel);
					List<PackageDocument.Assignment> assignments = new ArrayList<>();
					if (write.assignments() != null) {
						for (FlowRequests.AssignmentWrite assignment : write.assignments()) {
							if (assignment == null || blank(assignment.field())) {
								continue;
							}
							requireField(target, assignment.field());
							assignments.add(new PackageDocument.Assignment(
									assignment.field().trim(),
									assignment.value() == null ? "" : assignment.value().trim()
							));
						}
					}
					if (assignments.isEmpty()) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A set step needs at least one field assignment");
					}
					steps.add(new PackageDocument.StepSpec(
							"SET",
							null,
							target.getLabel(),
							null,
							null,
							null,
							null,
							blankToNull(write.matchField()),
							blankToNull(write.matchFrom()),
							blankToNull(write.whenField()),
							write.whenValue() == null ? null : write.whenValue().trim(),
							write.createIfMissing(),
							write.updateExisting(),
							assignments
					));
				}
				case "SUBFLOW" -> {
					String subflow = blankToNull(write.subflow());
					if (subflow == null) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a callable subflow");
					}
					if (subflow.equalsIgnoreCase(flowName)) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow cannot call itself");
					}
					requireCallable(table, subflow);
					steps.add(new PackageDocument.StepSpec(
							"SUBFLOW",
							null, null, null, null, null, null, null, null, null, null, null, null, List.of(),
							subflow
					));
				}
				default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown flow step");
			}
		}
		return steps;
	}

	private void requireCallable(DataTable table, String subflow) {
		for (BehaviorDefinition definition : definitions.findByInstanceIdAndKindOrderByNameAsc(
				table.getApplication().getInstance().getId(),
				BehaviorKind.FLOW
		)) {
			PackageDocument.FlowSpec flow = read(definition.getDetail(), PackageDocument.FlowSpec.class);
			if (flow == null) {
				continue;
			}
			String name = blank(flow.name()) ? definition.getName() : flow.name();
			if (!subflow.equalsIgnoreCase(name) && !subflow.equalsIgnoreCase(definition.getName())) {
				continue;
			}
			if (!"SUBFLOW".equals(flow.when())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, subflow + " is not a callable subflow");
			}
			String wanted = table.getLabel() == null ? table.getName() : table.getLabel();
			if (flow.table() == null || (!wanted.equalsIgnoreCase(flow.table()) && !table.getName().equalsIgnoreCase(flow.table()))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, subflow + " runs on a different table");
			}
			return;
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown subflow " + subflow);
	}

	private FlowResponses.FlowResponse toFlow(BehaviorDefinition definition) {
		PackageDocument.FlowSpec flow = read(definition.getDetail(), PackageDocument.FlowSpec.class);
		if (flow == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Flow could not be read");
		}
		List<PackageDocument.StepSpec> steps = flow.steps() == null ? List.of() : flow.steps();
		List<FlowResponses.FlowStepResponse> nodes = new ArrayList<>();
		for (int index = 0; index < steps.size(); index += 1) {
			nodes.add(toStep(index, steps.get(index)));
		}
		String name = blank(flow.name()) ? definition.getName() : flow.name();
		return new FlowResponses.FlowResponse(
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

	private FlowResponses.FlowStepResponse toStep(int index, PackageDocument.StepSpec step) {
		String action = text(step.action()).toUpperCase(Locale.ROOT);
		String label;
		String detail;
		switch (action) {
			case "APPROVAL" -> {
				label = "Ask " + (text(step.approverField()).isBlank() ? "approver" : text(step.approverField()));
				detail = "Wait for approval";
			}
			case "NOTIFY" -> {
				label = text(step.notification()).isBlank() ? "Send notification" : text(step.notification());
				detail = text(step.recipientField());
			}
			case "TASK" -> {
				label = text(step.shortDescription()).isBlank() ? "Create task" : text(step.shortDescription());
				detail = text(step.assignmentGroup()).isBlank()
						? text(step.taskTable())
						: text(step.taskTable()) + " → " + text(step.assignmentGroup());
			}
			case "SET" -> {
				label = text(step.taskTable()).isBlank() ? "Set fields" : "Update " + text(step.taskTable());
				detail = "";
			}
			case "SUBFLOW" -> {
				label = text(step.subflow()).isBlank() ? "Call subflow" : "Call " + text(step.subflow());
				detail = text(step.subflow());
			}
			default -> {
				label = action;
				detail = "";
			}
		}
		List<FlowResponses.FlowAssignment> assignments = new ArrayList<>();
		if (step.assignments() != null) {
			for (PackageDocument.Assignment assignment : step.assignments()) {
				assignments.add(new FlowResponses.FlowAssignment(text(assignment.field()), text(assignment.value())));
			}
		}
		return new FlowResponses.FlowStepResponse(
				index,
				action,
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
				assignments,
				text(step.subflow())
		);
	}

	private BehaviorDefinition requireFlow(PlatformPrincipal principal, UUID flowId) {
		BehaviorDefinition definition = definitions.findById(flowId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Flow not found"));
		if (!definition.getInstance().getId().equals(principal.getInstanceId()) || definition.getKind() != BehaviorKind.FLOW) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Flow not found");
		}
		return definition;
	}

	private DataTable requireTable(PlatformPrincipal principal, String label) {
		DataTable table = requireTableByLabel(principal.getInstanceId(), label);
		catalogService.requireReadable(principal, table.getId());
		return tableRepository.findDetailed(table.getId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
	}

	private DataTable requireTableByLabel(UUID instanceId, String label) {
		String name = Names.code(label == null ? "" : label);
		for (DataTable table : tableRepository.findForInstance(instanceId)) {
			if (name.equals(table.getName()) || (label != null && label.trim().equalsIgnoreCase(table.getLabel()))) {
				return tableRepository.findDetailed(table.getId())
						.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown table " + label);
	}

	private void requireField(DataTable table, String labelOrName) {
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		String wanted = labelOrName.trim();
		for (FieldDefinition field : fields) {
			if (wanted.equalsIgnoreCase(field.getLabel()) || wanted.equalsIgnoreCase(field.getName())) {
				return;
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown field " + labelOrName);
	}

	private String applicationCode(DataTable table) {
		String slug = table.getApplication() == null ? "STUDIO" : table.getApplication().getSlug();
		if (slug == null || slug.isBlank()) {
			return "STUDIO";
		}
		return slug.trim().toUpperCase(Locale.ROOT);
	}

	private <T> T read(String detail, Class<T> type) {
		try {
			return json.readValue(detail, type);
		} catch (RuntimeException failure) {
			return null;
		}
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (principal.getRoles() == null || !principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access is required");
		}
	}

	private static boolean blank(String value) {
		return value == null || value.isBlank();
	}

	private static String text(String value) {
		return value == null ? "" : value;
	}

	private static String blankToNull(String value) {
		return blank(value) ? null : value.trim();
	}

}
