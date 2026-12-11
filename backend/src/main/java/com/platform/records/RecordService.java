package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import com.platform.behavior.BehaviorService;
import com.platform.catalog.CatalogService;
import com.platform.catalog.AccessService;
import com.platform.catalog.LayoutService;
import com.platform.catalog.ListQuery;
import com.platform.catalog.PhysicalTableStore;
import com.platform.catalog.PolicyView;
import com.platform.catalog.UiPolicyService;
import com.platform.catalog.PhysicalTableStore.StoredRecord;
import com.platform.conditions.Condition;
import com.platform.conditions.ConditionSql;
import com.platform.conditions.SqlPredicate;
import com.platform.domain.AccessOperation;
import com.platform.domain.AuditEntry;
import com.platform.domain.AuditEntryRepository;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import com.platform.domain.JournalKind;
import com.platform.domain.PlatformGroupRepository;
import com.platform.domain.PlatformUserRepository;
import com.platform.domain.TaskCounter;
import com.platform.domain.TaskCounterRepository;
import com.platform.integration.OutboundChange;
import com.platform.integration.OutboundService;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RecordService {

	public static final String CREATED_EVENT = "__created__";
	public static final String DELETED_EVENT = "__deleted__";

	private final CatalogService catalogService;
	private final PhysicalTableStore physicalTableStore;
	private final LayoutService layoutService;
	private final TaskCounterRepository taskCounterRepository;
	private final DataTableRepository tableRepository;
	private final PlatformUserRepository userRepository;
	private final PlatformGroupRepository groupRepository;
	private final AuditEntryRepository auditRepository;
	private final AccessService accessService;
	private final BehaviorService behaviorService;
	private final OutboundService outboundService;
	private final UiPolicyService uiPolicyService;

	public RecordService(
			CatalogService catalogService,
			PhysicalTableStore physicalTableStore,
			LayoutService layoutService,
			TaskCounterRepository taskCounterRepository,
			DataTableRepository tableRepository,
			PlatformUserRepository userRepository,
			PlatformGroupRepository groupRepository,
			AuditEntryRepository auditRepository,
			AccessService accessService,
			@Lazy BehaviorService behaviorService,
			OutboundService outboundService,
			UiPolicyService uiPolicyService
	) {
		this.catalogService = catalogService;
		this.physicalTableStore = physicalTableStore;
		this.layoutService = layoutService;
		this.taskCounterRepository = taskCounterRepository;
		this.tableRepository = tableRepository;
		this.userRepository = userRepository;
		this.groupRepository = groupRepository;
		this.auditRepository = auditRepository;
		this.accessService = accessService;
		this.behaviorService = behaviorService;
		this.outboundService = outboundService;
		this.uiPolicyService = uiPolicyService;
	}

	@Transactional
	public List<RecordResponse> list(PlatformPrincipal principal, UUID tableId) {
		return list(principal, tableId, List.of());
	}

	@Transactional
	public List<RecordResponse> list(PlatformPrincipal principal, UUID tableId, List<Condition> filters) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		ListQuery query = layoutService.queryFor(table, fields);
		Set<String> fieldNames = fields.stream()
				.filter(field -> field.getFieldType() != FieldType.JOURNAL)
				.map(FieldDefinition::getName)
				.collect(Collectors.toSet());
		SqlPredicate rowAccess = accessService.rowPredicate(principal, table, AccessOperation.READ, fieldNames);
		SqlPredicate reportFilter = filters == null || filters.isEmpty()
				? SqlPredicate.none()
				: ConditionSql.andAll(filters, accessService.contextOf(principal), fieldNames);
		SqlPredicate combined = SqlPredicate.and(rowAccess, reportFilter);
		Map<UUID, Map<String, String>> journals = physicalTableStore.latestJournals(table.getId());
		return physicalTableStore.list(table.getStorageName(), principal.getInstanceId(), fields, query, combined).stream()
				.filter(record -> accessService.canRow(principal, table, AccessOperation.READ, record.values()))
				.map(record -> hide(principal, table, fields, present(principal, table, fields, toResponse(record, fields, journals.getOrDefault(record.id(), Map.of())))))
				.toList();
	}

	@Transactional(readOnly = true)
	public RecordResponse get(PlatformPrincipal principal, UUID tableId, UUID recordId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		StoredRecord record = physicalTableStore.require(table.getStorageName(), principal.getInstanceId(), recordId, fields);
		if (!accessService.canRow(principal, table, AccessOperation.READ, record.values())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
		}
		Map<String, String> journals = physicalTableStore.latestJournals(table.getId()).getOrDefault(record.id(), Map.of());
		return hide(principal, table, fields, present(principal, table, fields, toResponse(record, fields, journals)));
	}

	@Transactional
	public RecordResponse create(PlatformPrincipal principal, UUID tableId, SaveRecordRequest request) {
		DataTable table = catalogService.requireInInstance(principal, tableId);
		if (!accessService.can(principal, table, AccessOperation.CREATE)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot create a record");
		}
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		Map<String, String> submitted = lockFields(principal, table, fields, request.values(), null);
		submitted = behaviorService.beforeWrite(principal, table, fields, submitted, null);
		submitted = taskValues(principal, table, submitted, null);
		if (!accessService.canRow(principal, table, AccessOperation.CREATE, submitted)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot create this record");
		}
		return insert(principal, table, fields, submitted, true);
	}

	@Transactional
	public RecordResponse createGenerated(PlatformPrincipal principal, UUID tableId, Map<String, String> values) {
		DataTable table = catalogService.requireInInstance(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		Map<String, String> submitted = behaviorService.beforeWrite(principal, table, fields, new LinkedHashMap<>(values), null);
		submitted = taskValues(principal, table, submitted, null);
		return insert(principal, table, fields, submitted, false);
	}

	@Transactional
	public RecordResponse update(PlatformPrincipal principal, UUID tableId, UUID recordId, SaveRecordRequest request) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		StoredRecord existing = physicalTableStore.require(table.getStorageName(), principal.getInstanceId(), recordId, fields);
		if (!accessService.canRow(principal, table, AccessOperation.READ, existing.values())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
		}
		if (!accessService.can(principal, table, AccessOperation.WRITE) || !accessService.canRow(principal, table, AccessOperation.WRITE, existing.values())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot update this record");
		}
		Map<String, String> current = physicalTableStore.latestJournals(table.getId()).getOrDefault(recordId, Map.of());
		Map<String, String> submitted = lockFields(principal, table, fields, request.values(), existing);
		submitted = behaviorService.beforeWrite(principal, table, fields, submitted, recordId);
		submitted = taskValues(principal, table, submitted, existing);
		submitted = applyReadOnlyPolicies(table, submitted, existing);
		guardWorkNotes(principal, table, fields, submitted, existing.values());
		Prepared prepared = prepare(principal.getInstanceId(), table, fields, submitted, current);
		StoredRecord record = physicalTableStore.update(
				table.getStorageName(),
				principal.getInstanceId(),
				principal.getUserId(),
				recordId,
				fields,
				prepared.columns()
		);
		appendJournals(table.getId(), record.id(), principal.getUserId(), prepared.journals());
		List<OutboundChange> changes = audit(table, record.id(), principal.getUserId(), existing.values(), record.values(), current, prepared.journals());
		outboundService.afterSave(principal.getInstanceId(), table.getLabel(), text(record.values().get("number")), changes);
		behaviorService.afterWrite(principal, table, fields, record.id(), record.values(), "AFTER_UPDATE");
		return hide(principal, table, fields, present(principal, table, fields, toResponse(record, fields, prepared.journalDisplay())));
	}

	@Transactional
	public void delete(PlatformPrincipal principal, UUID tableId, UUID recordId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		StoredRecord existing = physicalTableStore.require(table.getStorageName(), principal.getInstanceId(), recordId, fields);
		if (!accessService.canRow(principal, table, AccessOperation.READ, existing.values())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
		}
		if (!accessService.can(principal, table, AccessOperation.DELETE) || !accessService.canRow(principal, table, AccessOperation.DELETE, existing.values())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot delete this record");
		}
		auditLifecycle(table, recordId, principal.getUserId(), DELETED_EVENT);
		physicalTableStore.deactivate(
				table.getStorageName(),
				principal.getInstanceId(),
				principal.getUserId(),
				recordId
		);
	}

	@Transactional(readOnly = true)
	public List<AuditResponse> history(PlatformPrincipal principal, UUID tableId, UUID recordId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		StoredRecord record = physicalTableStore.require(table.getStorageName(), principal.getInstanceId(), recordId, fields);
		if (!accessService.canRow(principal, table, AccessOperation.READ, record.values())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
		}
		boolean visible = !table.isExtendsTask() || canWork(principal, record.values());
		Map<String, JournalKind> journalKinds = new LinkedHashMap<>();
		for (FieldDefinition field : fields) {
			if (field.getFieldType() == FieldType.JOURNAL && field.getJournalKind() != null) {
				journalKinds.put(field.getName(), field.getJournalKind());
			}
		}
		Set<String> workNotes = journalKinds.entrySet().stream()
				.filter(entry -> entry.getValue() == JournalKind.WORK_NOTE)
				.map(Map.Entry::getKey)
				.collect(java.util.stream.Collectors.toSet());
		List<AuditResponse> responses = new ArrayList<>();
		for (AuditEntry entry : auditRepository.findByTableIdAndRecordIdOrderByCreatedAtAsc(table.getId(), recordId)) {
			if (journalKinds.containsKey(entry.getFieldName())) {
				continue;
			}
			boolean lifecycle = CREATED_EVENT.equals(entry.getFieldName()) || DELETED_EVENT.equals(entry.getFieldName());
			if (!lifecycle && !accessService.canField(principal, table, AccessOperation.READ, entry.getFieldName())) {
				continue;
			}
			String kind = CREATED_EVENT.equals(entry.getFieldName())
					? "CREATED"
					: DELETED_EVENT.equals(entry.getFieldName()) ? "DELETED" : "CHANGE";
			responses.add(new AuditResponse(
					entry.getFieldName(),
					text(entry.getOldValue()),
					text(entry.getNewValue()),
					entry.getCreatedAt(),
					entry.getCreatedBy().getDisplayName(),
					kind
			));
		}
		for (PhysicalTableStore.StoredJournal journal : physicalTableStore.journalsFor(table.getId(), recordId)) {
			JournalKind kind = journalKinds.get(journal.fieldName());
			if (kind == null) {
				continue;
			}
			if (!visible && kind == JournalKind.WORK_NOTE) {
				continue;
			}
			if (!accessService.canField(principal, table, AccessOperation.READ, journal.fieldName())) {
				continue;
			}
			responses.add(new AuditResponse(
					journal.fieldName(),
					"",
					text(journal.body()),
					journal.createdAt(),
					journal.author(),
					kind == JournalKind.WORK_NOTE ? "WORK_NOTE" : "COMMENT"
			));
		}
		responses.sort(java.util.Comparator.comparing(AuditResponse::createdAt));
		return responses;
	}

	private RecordResponse insert(PlatformPrincipal principal, DataTable table, List<FieldDefinition> fields, Map<String, String> submitted, boolean hideFromCaller) {
		guardWorkNotes(principal, table, fields, submitted, submitted);
		Prepared prepared = prepare(principal.getInstanceId(), table, fields, submitted, Map.of());
		StoredRecord record = physicalTableStore.insert(
				table.getStorageName(),
				principal.getInstanceId(),
				principal.getUserId(),
				fields,
				prepared.columns()
		);
		appendJournals(table.getId(), record.id(), principal.getUserId(), prepared.journals());
		List<OutboundChange> changes = audit(table, record.id(), principal.getUserId(), Map.of(), record.values(), Map.of(), prepared.journals());
		auditLifecycle(table, record.id(), principal.getUserId(), CREATED_EVENT);
		outboundService.afterSave(principal.getInstanceId(), table.getLabel(), text(record.values().get("number")), changes);
		behaviorService.afterWrite(principal, table, fields, record.id(), record.values(), "AFTER_INSERT");
		RecordResponse response = present(principal, table, fields, toResponse(record, fields, prepared.journalDisplay()));
		return hideFromCaller ? hide(principal, table, fields, response) : response;
	}

	private void appendJournals(UUID tableId, UUID recordId, UUID userId, Map<String, String> journals) {
		for (Map.Entry<String, String> entry : journals.entrySet()) {
			physicalTableStore.addJournal(tableId, recordId, entry.getKey(), entry.getValue(), userId);
		}
	}

	private Map<String, String> applyReadOnlyPolicies(
			DataTable table,
			Map<String, String> submitted,
			StoredRecord existing
	) {
		PolicyView policy = uiPolicyService.view(table.getId(), submitted);
		if (policy.readOnly().isEmpty()) {
			return submitted;
		}
		Map<String, String> locked = new LinkedHashMap<>(submitted);
		for (String name : policy.readOnly()) {
			locked.put(name, existing.values().getOrDefault(name, ""));
		}
		return locked;
	}

	private Map<String, String> lockFields(
			PlatformPrincipal principal,
			DataTable table,
			List<FieldDefinition> fields,
			Map<String, String> submitted,
			StoredRecord existing
	) {
		Map<String, String> values = new LinkedHashMap<>(submitted);
		for (FieldDefinition field : fields) {
			boolean writable = accessService.canField(principal, table, AccessOperation.WRITE, field.getName())
					&& accessService.canField(principal, table, AccessOperation.READ, field.getName());
			if (writable) {
				continue;
			}
			if (existing == null || field.getFieldType() == FieldType.JOURNAL) {
				values.remove(field.getName());
			} else {
				values.put(field.getName(), existing.values().getOrDefault(field.getName(), ""));
			}
		}
		return values;
	}

	private RecordResponse hide(PlatformPrincipal principal, DataTable table, List<FieldDefinition> fields, RecordResponse response) {
		Map<String, String> values = new LinkedHashMap<>(response.values());
		for (FieldDefinition field : fields) {
			if (!accessService.canField(principal, table, AccessOperation.READ, field.getName())) {
				values.remove(field.getName());
			}
		}
		return new RecordResponse(
				response.id(),
				values,
				response.createdAt(),
				response.updatedAt(),
				response.createdBy(),
				response.updatedBy(),
				response.updateCount(),
				response.active(),
				response.workNotesVisible()
		);
	}

	private Map<String, String> taskValues(
			PlatformPrincipal principal,
			DataTable table,
			Map<String, String> submitted,
			StoredRecord existing
	) {
		if (!table.isExtendsTask()) {
			return submitted;
		}
		Map<String, String> values = new LinkedHashMap<>(submitted);
		if (existing == null) {
			values.put("number", nextNumber(table));
			if (blank(values.get("state"))) {
				values.put("state", "Open");
			}
			if (blank(values.get("opened_by"))) {
				values.put("opened_by", principal.getUserId().toString());
			}
			values.put("opened_at", Instant.now().toString());
			values.put("closed_at", "Closed".equals(values.get("state")) ? Instant.now().toString() : "");
		} else {
			if (existing.id().toString().equals(blankToEmpty(values.get("parent")))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A task cannot be its own parent");
			}
			values.put("number", existing.values().getOrDefault("number", ""));
			values.put("opened_at", existing.values().getOrDefault("opened_at", ""));
			String state = blank(values.get("state")) ? existing.values().getOrDefault("state", "") : values.get("state");
			String closed = existing.values().getOrDefault("closed_at", "");
			values.put("closed_at", "Closed".equals(state) ? (closed.isBlank() ? Instant.now().toString() : closed) : "");
		}
		return values;
	}

	private String nextNumber(DataTable table) {
		TaskCounter counter = taskCounterRepository.lock(table.getId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "This table has no number counter"));
		int next = counter.getNextNumber();
		counter.setNextNumber(next + 1);
		return table.getNumberPrefix() + String.format("%07d", next);
	}

	private void guardWorkNotes(
			PlatformPrincipal principal,
			DataTable table,
			List<FieldDefinition> fields,
			Map<String, String> submitted,
			Map<String, String> assignment
	) {
		if (!table.isExtendsTask() || canWork(principal, assignment)) {
			return;
		}
		for (FieldDefinition field : fields) {
			if (field.getJournalKind() == JournalKind.WORK_NOTE && !blank(submitted.get(field.getName()))) {
				throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot add a work note");
			}
		}
	}

	private boolean canWork(PlatformPrincipal principal, Map<String, String> assignment) {
		if ("ADMIN".equals(principal.getRole()) || principal.getRoles().contains("ADMIN")) {
			return true;
		}
		if (principal.getUserId().toString().equals(assignment.getOrDefault("assigned_to", ""))) {
			return true;
		}
		String group = assignment.getOrDefault("assignment_group", "");
		if (group.isBlank()) {
			return false;
		}
		try {
			return groupRepository.countMembership(UUID.fromString(group), principal.getUserId(), principal.getInstanceId()) > 0;
		} catch (IllegalArgumentException exception) {
			return false;
		}
	}

	private RecordResponse present(PlatformPrincipal principal, DataTable table, List<FieldDefinition> fields, RecordResponse response) {
		boolean visible = !table.isExtendsTask() || canWork(principal, response.values());
		if (visible) {
			return new RecordResponse(
					response.id(),
					response.values(),
					response.createdAt(),
					response.updatedAt(),
					response.createdBy(),
					response.updatedBy(),
					response.updateCount(),
					response.active(),
					true
			);
		}
		Map<String, String> values = new LinkedHashMap<>(response.values());
		for (FieldDefinition field : fields) {
			if (field.getJournalKind() == JournalKind.WORK_NOTE) {
				values.remove(field.getName());
			}
		}
		return new RecordResponse(
				response.id(),
				values,
				response.createdAt(),
				response.updatedAt(),
				response.createdBy(),
				response.updatedBy(),
				response.updateCount(),
				response.active(),
				false
		);
	}

	private List<OutboundChange> audit(
			DataTable table,
			UUID recordId,
			UUID userId,
			Map<String, String> before,
			Map<String, String> after,
			Map<String, String> previousJournals,
			Map<String, String> journals
	) {
		Instant now = Instant.now();
		List<AuditEntry> entries = new ArrayList<>();
		for (Map.Entry<String, String> entry : after.entrySet()) {
			String oldValue = before.getOrDefault(entry.getKey(), "");
			String newValue = entry.getValue() == null ? "" : entry.getValue();
			if (!oldValue.equals(newValue)) {
				entries.add(entry(table, recordId, userId, entry.getKey(), oldValue, newValue, now));
			}
		}
		for (Map.Entry<String, String> entry : journals.entrySet()) {
			entries.add(entry(table, recordId, userId, entry.getKey(), previousJournals.getOrDefault(entry.getKey(), ""), entry.getValue(), now));
		}
		auditRepository.saveAll(entries);
		return entries.stream()
				.map(entry -> new OutboundChange(entry.getFieldName(), text(entry.getOldValue()), text(entry.getNewValue())))
				.toList();
	}

	private void auditLifecycle(DataTable table, UUID recordId, UUID userId, String event) {
		auditRepository.save(entry(table, recordId, userId, event, "", "", Instant.now()));
	}

	private AuditEntry entry(DataTable table, UUID recordId, UUID userId, String field, String oldValue, String newValue, Instant now) {
		AuditEntry audit = new AuditEntry();
		audit.setId(UUID.randomUUID());
		audit.setTable(table);
		audit.setRecordId(recordId);
		audit.setFieldName(field);
		audit.setOldValue(oldValue);
		audit.setNewValue(newValue);
		audit.setCreatedBy(userRepository.getReferenceById(userId));
		audit.setCreatedAt(now);
		return audit;
	}

	private Prepared prepare(
			UUID instanceId,
			DataTable table,
			List<FieldDefinition> fields,
			Map<String, String> submitted,
			Map<String, String> currentJournals
	) {
		Map<String, FieldDefinition> byName = new LinkedHashMap<>();
		for (FieldDefinition field : fields) {
			byName.put(field.getName(), field);
		}
		for (String key : submitted.keySet()) {
			if (!byName.containsKey(key)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown field " + key);
			}
		}
		PolicyView policy = uiPolicyService.view(table.getId(), submitted);
		Map<String, Object> columns = new LinkedHashMap<>();
		Map<String, String> journals = new LinkedHashMap<>();
		Map<String, String> journalDisplay = new LinkedHashMap<>();
		for (FieldDefinition field : fields) {
			String raw = submitted.get(field.getName());
			String value = raw == null ? "" : raw.trim();
			boolean demanded = !policy.hidden().contains(field.getName())
					&& (field.isRequired() || policy.required().contains(field.getName()));
			if (field.getFieldType() == FieldType.JOURNAL) {
				String current = currentJournals.getOrDefault(field.getName(), "");
				if (value.isEmpty()) {
					if (demanded && current.isEmpty()) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " is required");
					}
					journalDisplay.put(field.getName(), current);
					continue;
				}
				if (!value.equals(current)) {
					journals.put(field.getName(), value);
				}
				journalDisplay.put(field.getName(), value);
				continue;
			}
			if (value.isEmpty()) {
				if (demanded) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " is required");
				}
				columns.put(field.getName(), null);
				continue;
			}
			columns.put(field.getName(), checkType(instanceId, field, value));
		}
		return new Prepared(columns, journals, journalDisplay);
	}

	private Object checkType(UUID instanceId, FieldDefinition field, String value) {
		return switch (field.getFieldType()) {
			case TEXT -> value;
			case NUMBER -> number(field, value);
			case DATE -> date(field, value);
			case DATE_TIME -> Timestamp.from(dateTime(field, value));
			case BOOLEAN -> bool(field, value);
			case CHOICE -> choice(field, value);
			case REFERENCE -> reference(instanceId, field, value);
			case JOURNAL -> value;
		};
	}

	private BigDecimal number(FieldDefinition field, String value) {
		if (!value.matches("-?\\d+(\\.\\d+)?")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must be a number");
		}
		return new BigDecimal(value);
	}

	private Date date(FieldDefinition field, String value) {
		try {
			return Date.valueOf(LocalDate.parse(value));
		} catch (DateTimeParseException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must be a date");
		}
	}

	private Instant dateTime(FieldDefinition field, String value) {
		try {
			return Instant.parse(value);
		} catch (DateTimeParseException ignored) {
			try {
				return OffsetDateTime.parse(value).toInstant();
			} catch (DateTimeParseException ignoredAgain) {
				try {
					return LocalDateTime.parse(value).toInstant(ZoneOffset.UTC);
				} catch (DateTimeParseException exception) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must be a date and time");
				}
			}
		}
	}

	private Boolean bool(FieldDefinition field, String value) {
		if (value.equalsIgnoreCase("true")) {
			return true;
		}
		if (value.equalsIgnoreCase("false")) {
			return false;
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must be true or false");
	}

	private String choice(FieldDefinition field, String value) {
		if (!catalogService.choiceValues(field).contains(value)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must be one of the choices");
		}
		return value;
	}

	private UUID reference(UUID instanceId, FieldDefinition field, String value) {
		UUID recordId;
		try {
			recordId = UUID.fromString(value);
		} catch (IllegalArgumentException exception) {
			if (field.getReferenceTarget() == com.platform.domain.ReferenceTarget.GROUP) {
				return groupRepository.findByInstanceIdAndNameIgnoreCase(instanceId, value)
						.map(com.platform.domain.PlatformGroup::getId)
						.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must refer to a record"));
			}
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must refer to a record");
		}
		boolean found = switch (field.getReferenceTarget()) {
			case PERSON -> userRepository.existsByIdAndInstanceIdAndActiveTrue(recordId, instanceId);
			case GROUP -> groupRepository.existsByIdAndInstanceId(recordId, instanceId);
			case TASK -> taskExists(instanceId, recordId);
			case TABLE -> field.getReferenceTable() != null
					&& physicalTableStore.exists(field.getReferenceTable().getStorageName(), recordId, instanceId);
		};
		if (!found) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must refer to a record in this instance");
		}
		return recordId;
	}

	private boolean taskExists(UUID instanceId, UUID recordId) {
		for (DataTable table : tableRepository.findTaskTables(instanceId)) {
			if (physicalTableStore.exists(table.getStorageName(), recordId, instanceId)) {
				return true;
			}
		}
		return false;
	}

	private RecordResponse toResponse(StoredRecord record, List<FieldDefinition> fields, Map<String, String> journals) {
		Map<String, String> values = new LinkedHashMap<>(record.values());
		for (FieldDefinition field : fields) {
			if (field.getFieldType() == FieldType.JOURNAL) {
				values.put(field.getName(), journals.getOrDefault(field.getName(), ""));
			}
		}
		return new RecordResponse(
				record.id(),
				values,
				record.createdAt(),
				record.updatedAt(),
				record.createdBy(),
				record.updatedBy(),
				record.updateCount(),
				record.active(),
				true
		);
	}

	private static boolean blank(String value) {
		return value == null || value.isBlank();
	}

	private static String blankToEmpty(String value) {
		return value == null ? "" : value.trim();
	}

	private static String text(String value) {
		return value == null ? "" : value;
	}

	private record Prepared(Map<String, Object> columns, Map<String, String> journals, Map<String, String> journalDisplay) {
	}

}
