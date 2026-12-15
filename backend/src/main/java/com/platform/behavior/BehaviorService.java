package com.platform.behavior;

import com.platform.applications.PackageDocument;
import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.AccessService;
import com.platform.catalog.CatalogService;
import com.platform.catalog.Names;
import com.platform.catalog.PhysicalTableStore;
import com.platform.catalog.PhysicalTableStore.StoredRecord;
import com.platform.directory.EffectiveRoleService;
import com.platform.domain.AccessOperation;
import com.platform.domain.ApprovalRequest;
import com.platform.domain.ApprovalRequestRepository;
import com.platform.domain.BehaviorDefinition;
import com.platform.domain.BehaviorDefinitionRepository;
import com.platform.domain.BehaviorKind;
import com.platform.domain.CustomerInstance;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import com.platform.domain.FlowRun;
import com.platform.domain.FlowRunRepository;
import com.platform.domain.NotificationMessage;
import com.platform.domain.NotificationMessageRepository;
import com.platform.domain.PlatformGroup;
import com.platform.domain.PlatformGroupRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import com.platform.domain.SlaClock;
import com.platform.domain.SlaClockRepository;
import com.platform.records.RecordService;
import com.platform.records.SaveRecordRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class BehaviorService {

	private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

	private final JsonMapper json = JsonMapper.builder().build();
	private final BehaviorDefinitionRepository definitionRepository;
	private final FlowRunRepository runRepository;
	private final ApprovalRequestRepository approvalRepository;
	private final NotificationMessageRepository messageRepository;
	private final SlaClockRepository clockRepository;
	private final DataTableRepository tableRepository;
	private final CatalogService catalogService;
	private final PhysicalTableStore physicalTableStore;
	private final RecordService recordService;
	private final AccessService accessService;
	private final PlatformUserRepository userRepository;
	private final PlatformGroupRepository groupRepository;
	private final EffectiveRoleService roleService;
	private final MailGateway mailGateway;

	public BehaviorService(
			BehaviorDefinitionRepository definitionRepository,
			FlowRunRepository runRepository,
			ApprovalRequestRepository approvalRepository,
			NotificationMessageRepository messageRepository,
			SlaClockRepository clockRepository,
			DataTableRepository tableRepository,
			CatalogService catalogService,
			PhysicalTableStore physicalTableStore,
			RecordService recordService,
			AccessService accessService,
			PlatformUserRepository userRepository,
			PlatformGroupRepository groupRepository,
			EffectiveRoleService roleService,
			MailGateway mailGateway
	) {
		this.definitionRepository = definitionRepository;
		this.runRepository = runRepository;
		this.approvalRepository = approvalRepository;
		this.messageRepository = messageRepository;
		this.clockRepository = clockRepository;
		this.tableRepository = tableRepository;
		this.catalogService = catalogService;
		this.physicalTableStore = physicalTableStore;
		this.recordService = recordService;
		this.accessService = accessService;
		this.userRepository = userRepository;
		this.groupRepository = groupRepository;
		this.roleService = roleService;
		this.mailGateway = mailGateway;
	}

	@Transactional
	public void install(CustomerInstance instance, String code, PackageDocument document) {
		for (PackageDocument.BusinessRuleSpec rule : list(document.businessRules())) {
			save(instance, code, BehaviorKind.RULE, rule.name(), json.writeValueAsString(rule));
		}
		for (PackageDocument.FlowSpec flow : list(document.flows())) {
			if (blank(flow.table()) || flow.steps() == null || flow.steps().isEmpty()) {
				continue;
			}
			save(instance, code, BehaviorKind.FLOW, flow.name(), json.writeValueAsString(flow));
		}
		for (PackageDocument.NotificationSpec notification : list(document.notifications())) {
			if (blank(notification.subject())) {
				continue;
			}
			save(instance, code, BehaviorKind.NOTIFICATION, notification.name(), json.writeValueAsString(notification));
		}
		for (PackageDocument.SlaSpec sla : list(document.slas())) {
			if (blank(sla.table()) || blank(sla.startField())) {
				continue;
			}
			save(instance, code, BehaviorKind.SLA, sla.name(), json.writeValueAsString(sla));
		}
	}

	@Transactional
	public Map<String, String> beforeWrite(PlatformPrincipal principal, DataTable table, List<FieldDefinition> fields, Map<String, String> submitted, UUID existingId) {
		Map<String, String> values = new LinkedHashMap<>(submitted);
		for (BehaviorDefinition definition : definitions(principal.getInstanceId(), BehaviorKind.RULE)) {
			PackageDocument.BusinessRuleSpec rule = json.readValue(definition.getDetail(), PackageDocument.BusinessRuleSpec.class);
			if (!sameTable(table, rule.table())) {
				continue;
			}
			if (!blank(rule.uniqueField())) {
				unique(principal, table, fields, values, existingId, rule);
				continue;
			}
			if (!alwaysOrEquals(fields, values, rule.conditionField(), rule.conditionValue())) {
				continue;
			}
			if (!blank(rule.rejectMessage())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, rule.rejectMessage());
			}
			if (!blank(rule.setField())) {
				FieldDefinition field = field(fields, rule.setField());
				values.put(field.getName(), rule.setValue() == null ? "" : rule.setValue());
			}
		}
		return values;
	}

	@Transactional
	public void afterWrite(PlatformPrincipal principal, DataTable table, List<FieldDefinition> fields, UUID recordId, Map<String, String> values, String timing) {
		int depth = DEPTH.get();
		if (depth > 4) {
			return;
		}
		DEPTH.set(depth + 1);
		try {
			startFlows(principal, table, fields, recordId, values, timing);
			evaluate(principal.getInstanceId(), table, fields, recordId, values);
		} finally {
			if (depth == 0) {
				DEPTH.remove();
			} else {
				DEPTH.set(depth);
			}
		}
	}

	@Transactional(readOnly = true)
	public List<ApprovalResponse> approvals(PlatformPrincipal principal) {
		return approvalRepository.findByInstanceIdAndAskedUserIdOrderByAskedAtAsc(principal.getInstanceId(), principal.getUserId()).stream()
				.map(this::approval)
				.toList();
	}

	@Transactional
	public ApprovalResponse decide(PlatformPrincipal principal, UUID approvalId, String decision) {
		ApprovalRequest approval = approvalRepository.findById(approvalId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Approval not found"));
		if (!approval.getInstance().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Approval not found");
		}
		if (!approval.getAskedUser().getId().equals(principal.getUserId())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This approval is for someone else");
		}
		if (!"PENDING".equals(approval.getDecision())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This approval is already decided");
		}
		String choice = decision.trim().toUpperCase(Locale.ROOT);
		if (!"APPROVED".equals(choice) && !"REJECTED".equals(choice)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An approval is approved or rejected");
		}
		approval.setDecision(choice);
		approval.setDecidedAt(Instant.now());
		FlowRun run = approval.getFlowRun();
		recordDecision(run, choice);
		if ("REJECTED".equals(choice)) {
			run.setStatus("REJECTED");
			return approval(approval);
		}
		PlatformPrincipal actor = roleService.load(run.getActorId());
		DataTable table = tableRepository.findDetailed(run.getTableId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		StoredRecord record = physicalTableStore.require(table.getStorageName(), actor.getInstanceId(), run.getRecordId(), fields);
		execute(actor, run, table, fields, record.values());
		return approval(approval);
	}

	@Transactional(readOnly = true)
	public List<NotificationResponse> notifications(PlatformPrincipal principal) {
		return messageRepository.findByInstanceIdAndRecipientIdOrderByCreatedAtAsc(principal.getInstanceId(), principal.getUserId()).stream()
				.map(message -> new NotificationResponse(
						message.getId(),
						message.getDefinitionName(),
						message.getSubject(),
						message.getBody(),
						message.getCreatedAt(),
						message.getEmailedAt()
				))
				.toList();
	}

	@Transactional
	public List<SlaClockResponse> clocks(PlatformPrincipal principal, UUID tableId, UUID recordId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		StoredRecord record = physicalTableStore.require(table.getStorageName(), principal.getInstanceId(), recordId, fields);
		if (!accessService.canRow(principal, table, AccessOperation.READ, record.values())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
		}
		evaluate(principal.getInstanceId(), table, fields, recordId, record.values());
		markDueBreaches(Instant.now());
		return clockRepository.findByRecordIdOrderByStartedAtAsc(recordId).stream()
				.filter(clock -> tableId.equals(clock.getTableId()))
				.map(clock -> new SlaClockResponse(clock.getDefinition().getName(), clock.getStartedAt(), clock.getPausedAt(), clock.getBreachAt(), clock.getBreachedAt()))
				.toList();
	}

	@Transactional
	public int markDueBreaches(Instant now) {
		Instant when = now == null ? Instant.now() : now;
		int marked = 0;
		for (SlaClock clock : clockRepository.findByBreachedAtIsNullAndPausedAtIsNullAndBreachAtLessThanEqual(when)) {
			clock.setBreachedAt(when);
			clockRepository.save(clock);
			marked++;
		}
		return marked;
	}

	private void startFlows(PlatformPrincipal principal, DataTable table, List<FieldDefinition> fields, UUID recordId, Map<String, String> values, String timing) {
		for (BehaviorDefinition definition : definitions(principal.getInstanceId(), BehaviorKind.FLOW)) {
			PackageDocument.FlowSpec flow = json.readValue(definition.getDetail(), PackageDocument.FlowSpec.class);
			if (blank(flow.table()) || flow.steps() == null || flow.steps().isEmpty() || !sameTable(table, flow.table()) || !timing.equals(flow.when())) {
				continue;
			}
			if (!alwaysOrEquals(fields, values, flow.conditionField(), flow.conditionValue())) {
				continue;
			}
			if (runRepository.existsByDefinitionIdAndRecordId(definition.getId(), recordId)) {
				continue;
			}
			FlowRun run = new FlowRun();
			run.setId(UUID.randomUUID());
			run.setInstance(definition.getInstance());
			run.setDefinition(definition);
			run.setTableId(table.getId());
			run.setRecordId(recordId);
			run.setNextStep(0);
			run.setStatus("RUNNING");
			run.setActorId(principal.getUserId());
			run.setStartedAt(Instant.now());
			run = runRepository.saveAndFlush(run);
			execute(principal, run, table, fields, values);
		}
	}

	private void execute(PlatformPrincipal actor, FlowRun run, DataTable table, List<FieldDefinition> fields, Map<String, String> values) {
		PackageDocument.FlowSpec flow = json.readValue(run.getDefinition().getDetail(), PackageDocument.FlowSpec.class);
		List<PackageDocument.StepSpec> steps = flow.steps() == null ? List.of() : flow.steps();
		for (int index = run.getNextStep(); index < steps.size(); index++) {
			PackageDocument.StepSpec step = steps.get(index);
			switch (step.action()) {
				case "APPROVAL" -> {
					ask(actor, run, table, fields, values, step, index);
					return;
				}
				case "TASK" -> createTask(actor, table, run.getRecordId(), values, step);
				case "NOTIFY" -> notify(actor, table, fields, values, run.getRecordId(), step);
				case "SET" -> setRelated(actor, table, fields, values, step);
				default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow step asks for approval, creates a task, sends a notification, or sets a field");
			}
		}
		run.setNextStep(steps.size());
		run.setStatus("COMPLETED");
	}

	private void recordDecision(FlowRun run, String choice) {
		DataTable table = tableRepository.findDetailed(run.getTableId()).orElse(null);
		if (table == null) {
			return;
		}
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		FieldDefinition decision = null;
		for (FieldDefinition field : fields) {
			if ("decision".equals(field.getName()) && field.getFieldType() == FieldType.CHOICE) {
				decision = field;
				break;
			}
		}
		if (decision == null) {
			return;
		}
		String label = "APPROVED".equals(choice) ? "Approved" : "Rejected";
		if (!catalogService.choiceValues(decision).contains(label)) {
			return;
		}
		PlatformPrincipal actor = roleService.load(run.getActorId());
		StoredRecord record = physicalTableStore.require(table.getStorageName(), actor.getInstanceId(), run.getRecordId(), fields);
		Map<String, String> values = new LinkedHashMap<>(record.values());
		values.put(decision.getName(), label);
		recordService.update(actor, table.getId(), run.getRecordId(), new SaveRecordRequest(values));
	}

	private void ask(PlatformPrincipal actor, FlowRun run, DataTable table, List<FieldDefinition> fields, Map<String, String> values, PackageDocument.StepSpec step, int index) {
		PlatformUser asked = person(actor.getInstanceId(), fields, values, step.approverField());
		ApprovalRequest approval = new ApprovalRequest();
		approval.setId(UUID.randomUUID());
		approval.setInstance(run.getInstance());
		approval.setFlowRun(run);
		approval.setAskedUser(asked);
		approval.setDecision("PENDING");
		approval.setAskedAt(Instant.now());
		approvalRepository.save(approval);
		run.setNextStep(index + 1);
		run.setStatus("WAITING");
	}

	private void createTask(PlatformPrincipal actor, DataTable source, UUID recordId, Map<String, String> sourceValues, PackageDocument.StepSpec step) {
		DataTable target = requireTable(actor.getInstanceId(), step.taskTable());
		if (!target.isExtendsTask()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow task uses a table that extends Task");
		}
		Map<String, String> values = new LinkedHashMap<>();
		values.put("short_description", step.shortDescription());
		values.put("assignment_group", group(target, step.assignmentGroup()).getId().toString());
		if (source.isExtendsTask()) {
			values.put("parent", recordId.toString());
		}
		String openedFor = sourceValues.getOrDefault("opened_for", "");
		if (!openedFor.isBlank()) {
			values.put("opened_for", openedFor);
		}
		recordService.create(actor, target.getId(), new SaveRecordRequest(values));
	}

	private void setRelated(PlatformPrincipal actor, DataTable source, List<FieldDefinition> sourceFields, Map<String, String> sourceValues, PackageDocument.StepSpec step) {
		DataTable target = requireTable(actor.getInstanceId(), step.taskTable());
		List<FieldDefinition> targetFields = catalogService.fieldsOf(target);
		String matchName = blank(step.matchField()) ? "" : field(targetFields, step.matchField()).getName();
		String wanted = blank(step.matchFrom())
				? sourceValues.getOrDefault("opened_for", "")
				: sourceValues.getOrDefault(field(sourceFields, step.matchFrom()).getName(), "");
		List<com.platform.records.RecordResponse> matched = new ArrayList<>();
		for (com.platform.records.RecordResponse row : recordService.list(actor, target.getId())) {
			if (!matchName.isEmpty() && !wanted.equals(row.values().getOrDefault(matchName, ""))) {
				continue;
			}
			if (!blank(step.whenField())) {
				String actual = row.values().getOrDefault(field(targetFields, step.whenField()).getName(), "");
				String expected = step.whenValue() == null ? "" : step.whenValue();
				if (!actual.trim().equals(expected.trim())) {
					continue;
				}
			}
			matched.add(row);
		}
		boolean updateExisting = step.updateExisting() == null || step.updateExisting();
		if (matched.isEmpty()) {
			if (Boolean.TRUE.equals(step.createIfMissing())) {
				Map<String, String> created = new LinkedHashMap<>();
				applyAssignments(actor, sourceFields, sourceValues, targetFields, created, step);
				if (target.isExtendsTask()) {
					String openedFor = sourceValues.getOrDefault("opened_for", "");
					if (!openedFor.isBlank()) {
						created.putIfAbsent("opened_for", openedFor);
					}
				}
				recordService.create(actor, target.getId(), new SaveRecordRequest(created));
			}
			return;
		}
		if (!updateExisting) {
			return;
		}
		for (com.platform.records.RecordResponse row : matched) {
			Map<String, String> values = new LinkedHashMap<>(row.values());
			applyAssignments(actor, sourceFields, sourceValues, targetFields, values, step);
			recordService.update(actor, target.getId(), row.id(), new SaveRecordRequest(values));
		}
	}

	private void applyAssignments(
			PlatformPrincipal actor,
			List<FieldDefinition> sourceFields,
			Map<String, String> sourceValues,
			List<FieldDefinition> targetFields,
			Map<String, String> values,
			PackageDocument.StepSpec step
	) {
		for (PackageDocument.Assignment assignment : step.assignments() == null ? List.<PackageDocument.Assignment>of() : step.assignments()) {
			String resolved = resolve(actor, sourceFields, sourceValues, assignment.value());
			if (resolved.isBlank()) {
				continue;
			}
			values.put(field(targetFields, assignment.field()).getName(), resolved);
		}
	}

	private String resolve(PlatformPrincipal actor, List<FieldDefinition> sourceFields, Map<String, String> sourceValues, String expression) {
		if (expression == null || expression.isBlank()) {
			return "";
		}
		for (String part : expression.split("\\|")) {
			String value = token(actor, sourceFields, sourceValues, part.trim());
			if (!value.isBlank()) {
				return value;
			}
		}
		return "";
	}

	private String token(PlatformPrincipal actor, List<FieldDefinition> sourceFields, Map<String, String> sourceValues, String raw) {
		if (!(raw.startsWith("{") && raw.endsWith("}"))) {
			return raw;
		}
		String body = raw.substring(1, raw.length() - 1).trim();
		if (body.equals("Today")) {
			return java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString();
		}
		int dot = body.indexOf('.');
		if (dot > 0) {
			DataTable related = requireTable(actor.getInstanceId(), body.substring(0, dot).trim());
			String fieldLabel = body.substring(dot + 1).trim();
			List<FieldDefinition> fields = catalogService.fieldsOf(related);
			String openedFor = sourceValues.getOrDefault("opened_for", "");
			for (com.platform.records.RecordResponse row : recordService.list(actor, related.getId())) {
				if (!openedFor.equals(row.values().get("opened_for"))) {
					continue;
				}
				if (fieldLabel.equals("id")) {
					return row.id().toString();
				}
				return row.values().getOrDefault(field(fields, fieldLabel).getName(), "");
			}
			return "";
		}
		return sourceValues.getOrDefault(field(sourceFields, body).getName(), "");
	}

	private void unique(PlatformPrincipal principal, DataTable table, List<FieldDefinition> fields, Map<String, String> values, UUID existingId, PackageDocument.BusinessRuleSpec rule) {
		String name = field(fields, rule.uniqueField()).getName();
		String value = values.getOrDefault(name, "");
		if (value.isBlank()) {
			return;
		}
		for (StoredRecord row : physicalTableStore.list(table.getStorageName(), principal.getInstanceId(), fields)) {
			if (existingId != null && existingId.equals(row.id())) {
				continue;
			}
			if (value.equals(row.values().getOrDefault(name, ""))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, rule.rejectMessage());
			}
		}
	}

	private void notify(PlatformPrincipal actor, DataTable table, List<FieldDefinition> fields, Map<String, String> values, UUID recordId, PackageDocument.StepSpec step) {
		BehaviorDefinition definition = notification(actor.getInstanceId(), step.notification());
		PackageDocument.NotificationSpec spec = json.readValue(definition.getDetail(), PackageDocument.NotificationSpec.class);
		PlatformUser recipient = person(actor.getInstanceId(), fields, values, step.recipientField());
		String subject = fill(spec.subject(), fields, values);
		String body = fill(spec.body(), fields, values);
		NotificationMessage message = new NotificationMessage();
		message.setId(UUID.randomUUID());
		message.setInstanceId(actor.getInstanceId());
		message.setRecipientId(recipient.getId());
		message.setDefinitionName(definition.getName());
		message.setSubject(subject);
		message.setBody(body);
		message.setTableId(table.getId());
		message.setRecordId(recordId);
		message.setCreatedAt(Instant.now());
		if (mailGateway.deliver(actor.getInstanceId(), recipient.getEmail(), subject, body)) {
			message.setEmailedAt(Instant.now());
		}
		messageRepository.save(message);
	}

	private void evaluate(UUID instanceId, DataTable table, List<FieldDefinition> fields, UUID recordId, Map<String, String> values) {
		for (BehaviorDefinition definition : definitions(instanceId, BehaviorKind.SLA)) {
			PackageDocument.SlaSpec sla = json.readValue(definition.getDetail(), PackageDocument.SlaSpec.class);
			if (blank(sla.table()) || !sameTable(table, sla.table())) {
				continue;
			}
			SlaClock clock = clockRepository.findByDefinitionIdAndRecordId(definition.getId(), recordId).orElse(null);
			if (clock == null) {
				if (!equals(fields, values, sla.startField(), sla.startValue())) {
					continue;
				}
				Instant started = Instant.now();
				clock = new SlaClock();
				clock.setId(UUID.randomUUID());
				clock.setInstanceId(instanceId);
				clock.setDefinition(definition);
				clock.setTableId(table.getId());
				clock.setRecordId(recordId);
				clock.setStartedAt(started);
				clock.setPausedSeconds(0);
				clock.setBreachAt(BusinessSchedule.breachAt(started, minutes(sla), schedule(sla), 0));
				clock = clockRepository.save(clock);
			} else if (!blank(sla.pauseField())) {
				if (equals(fields, values, sla.pauseField(), sla.pauseValue())) {
					if (clock.getPausedAt() == null && clock.getBreachedAt() == null) {
						clock.setPausedAt(Instant.now());
					}
				} else if (clock.getPausedAt() != null) {
					long extra = Duration.between(clock.getPausedAt(), Instant.now()).getSeconds();
					clock.setPausedSeconds(clock.getPausedSeconds() + Math.max(extra, 0));
					clock.setPausedAt(null);
					clock.setBreachAt(BusinessSchedule.breachAt(clock.getStartedAt(), minutes(sla), schedule(sla), clock.getPausedSeconds()));
				}
			}
			if (clock.getPausedAt() == null && clock.getBreachedAt() == null && !Instant.now().isBefore(clock.getBreachAt())) {
				clock.setBreachedAt(Instant.now());
			}
			clockRepository.save(clock);
		}
	}

	private void save(CustomerInstance instance, String code, BehaviorKind kind, String name, String detail) {
		BehaviorDefinition existing = definitionRepository.findByInstanceIdAndApplicationCodeAndKindAndName(instance.getId(), code, kind, name).orElse(null);
		if (existing != null) {
			if (kind == BehaviorKind.FLOW && !detail.equals(existing.getDetail())) {
				existing.setDetail(detail);
				definitionRepository.save(existing);
			}
			return;
		}
		BehaviorDefinition definition = new BehaviorDefinition();
		definition.setId(UUID.randomUUID());
		definition.setInstance(instance);
		definition.setApplicationCode(code);
		definition.setKind(kind);
		definition.setName(name);
		definition.setDetail(detail);
		definition.setCreatedAt(Instant.now());
		definitionRepository.save(definition);
	}

	private List<BehaviorDefinition> definitions(UUID instanceId, BehaviorKind kind) {
		return definitionRepository.findByInstanceIdAndKindOrderByNameAsc(instanceId, kind);
	}

	private BehaviorDefinition notification(UUID instanceId, String name) {
		for (BehaviorDefinition definition : definitions(instanceId, BehaviorKind.NOTIFICATION)) {
			if (definition.getName().equalsIgnoreCase(name)) {
				return definition;
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown notification " + name);
	}

	private DataTable requireTable(UUID instanceId, String label) {
		String name = Names.code(label);
		for (DataTable table : tableRepository.findForInstance(instanceId)) {
			if (name.equals(table.getName())) {
				return tableRepository.findDetailed(table.getId())
						.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown table " + label);
	}

	private PlatformGroup group(DataTable table, String name) {
		CustomerInstance instance = table.getApplication().getInstance();
		return groupRepository.findByInstanceIdAndNameIgnoreCase(instance.getId(), name.trim())
				.orElseGet(() -> {
					PlatformGroup created = new PlatformGroup();
					created.setId(UUID.randomUUID());
					created.setInstance(instance);
					created.setName(name.trim());
					created.setCreatedAt(Instant.now());
					return groupRepository.save(created);
				});
	}

	private PlatformUser person(UUID instanceId, List<FieldDefinition> fields, Map<String, String> values, String label) {
		FieldDefinition field = field(fields, label);
		String raw = values.getOrDefault(field.getName(), "").trim();
		if (raw.isEmpty()) {
			if ("manager".equals(field.getName()) || "Manager".equalsIgnoreCase(field.getLabel())) {
				throw new ResponseStatusException(
						HttpStatus.BAD_REQUEST,
						"Set a manager for this employee in People or on their Employee profile before starting leave"
				);
			}
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a person for " + field.getLabel());
		}
		UUID id;
		try {
			id = UUID.fromString(raw);
		} catch (IllegalArgumentException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must be a person");
		}
		PlatformUser user = userRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must be a person"));
		if (!user.getInstance().getId().equals(instanceId)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must be a person");
		}
		return user;
	}

	private FieldDefinition field(List<FieldDefinition> fields, String label) {
		String name = Names.code(label);
		for (FieldDefinition field : fields) {
			if (field.getName().equals(name)) {
				return field;
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown field " + label);
	}

	private boolean sameTable(DataTable table, String label) {
		return label != null && table.getName().equals(Names.code(label));
	}

	private boolean alwaysOrEquals(List<FieldDefinition> fields, Map<String, String> values, String fieldLabel, String expected) {
		if (blank(fieldLabel)) {
			return true;
		}
		return equals(fields, values, fieldLabel, expected);
	}

	private boolean equals(List<FieldDefinition> fields, Map<String, String> values, String fieldLabel, String expected) {
		if (blank(fieldLabel)) {
			return false;
		}
		FieldDefinition field = field(fields, fieldLabel);
		String actual = values.getOrDefault(field.getName(), "");
		return actual.trim().equals(expected == null ? "" : expected.trim());
	}

	private String fill(String template, List<FieldDefinition> fields, Map<String, String> values) {
		String text = template == null ? "" : template;
		List<FieldDefinition> ordered = new ArrayList<>(fields);
		ordered.sort((left, right) -> Integer.compare(right.getLabel().length(), left.getLabel().length()));
		for (FieldDefinition field : ordered) {
			text = text.replace("{" + field.getLabel() + "}", values.getOrDefault(field.getName(), ""));
		}
		return text;
	}

	private ApprovalResponse approval(ApprovalRequest approval) {
		FlowRun run = approval.getFlowRun();
		return new ApprovalResponse(
				approval.getId(),
				run.getDefinition().getName(),
				run.getTableId(),
				run.getRecordId(),
				approval.getAskedUser().getUsername(),
				approval.getDecision(),
				approval.getAskedAt(),
				approval.getDecidedAt()
		);
	}

	private int minutes(PackageDocument.SlaSpec sla) {
		return sla.durationMinutes() == null ? 0 : sla.durationMinutes();
	}

	private String schedule(PackageDocument.SlaSpec sla) {
		return blank(sla.schedule()) ? "CLOCK" : sla.schedule();
	}

	private boolean blank(String value) {
		return value == null || value.isBlank();
	}

	private <T> List<T> list(List<T> values) {
		return values == null ? List.of() : values;
	}

}
