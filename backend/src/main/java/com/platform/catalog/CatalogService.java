package com.platform.catalog;

import com.platform.applications.ModuleAccess;
import com.platform.auth.PlatformPrincipal;
import com.platform.domain.AccessOperation;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldChoice;
import com.platform.domain.FieldChoiceRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldDefinitionRepository;
import com.platform.domain.FieldType;
import com.platform.domain.JournalKind;
import com.platform.domain.PlatformApplication;
import com.platform.domain.PlatformApplicationRepository;
import com.platform.domain.PlatformGroup;
import com.platform.domain.PlatformGroupRepository;
import com.platform.domain.ReferenceTarget;
import com.platform.domain.TableKind;
import com.platform.domain.TaskCounter;
import com.platform.domain.TaskCounterRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class CatalogService {

	private static final Set<String> RESERVED = Set.of(
			"id", "instance_id", "created_at", "created_by", "updated_at", "updated_by", "update_count", "active"
	);

	private final CustomerInstanceRepository instanceRepository;
	private final PlatformApplicationRepository applicationRepository;
	private final PlatformGroupRepository groupRepository;
	private final DataTableRepository tableRepository;
	private final FieldDefinitionRepository fieldRepository;
	private final FieldChoiceRepository choiceRepository;
	private final PhysicalTableStore physicalTableStore;
	private final JsonValues jsonValues;
	private final TaskCounterRepository taskCounterRepository;
	private final AccessService accessService;
	private final ModuleAccess moduleAccess;

	public CatalogService(
			CustomerInstanceRepository instanceRepository,
			PlatformApplicationRepository applicationRepository,
			PlatformGroupRepository groupRepository,
			DataTableRepository tableRepository,
			FieldDefinitionRepository fieldRepository,
			FieldChoiceRepository choiceRepository,
			PhysicalTableStore physicalTableStore,
			JsonValues jsonValues,
			TaskCounterRepository taskCounterRepository,
			AccessService accessService,
			ModuleAccess moduleAccess
	) {
		this.instanceRepository = instanceRepository;
		this.applicationRepository = applicationRepository;
		this.groupRepository = groupRepository;
		this.tableRepository = tableRepository;
		this.fieldRepository = fieldRepository;
		this.choiceRepository = choiceRepository;
		this.physicalTableStore = physicalTableStore;
		this.jsonValues = jsonValues;
		this.taskCounterRepository = taskCounterRepository;
		this.accessService = accessService;
		this.moduleAccess = moduleAccess;
	}

	@Transactional(readOnly = true)
	public List<GroupResponse> listGroups(PlatformPrincipal principal) {
		return groupRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.map(group -> new GroupResponse(group.getId(), group.getName()))
				.toList();
	}

	@Transactional(readOnly = true)
	public List<TableSummaryResponse> listTables(PlatformPrincipal principal) {
		return tableRepository.findForInstance(principal.getInstanceId()).stream()
				.filter(table -> moduleAccess.allows(principal, table.getApplication().getName()))
				.filter(table -> canRead(principal, table))
				.map(table -> new TableSummaryResponse(
						table.getId(),
						table.getLabel(),
						table.getApplication().getName(),
						table.isExtendsTask()
				))
				.toList();
	}

	@Transactional(readOnly = true)
	public TableResponse getTable(PlatformPrincipal principal, UUID tableId) {
		DataTable table = requireReadable(principal, tableId);
		TableResponse response = toResponse(table);
		List<TableResponse.FieldResponse> visible = response.fields().stream()
				.filter(field -> accessService.canField(principal, table, AccessOperation.READ, field.name()))
				.toList();
		return new TableResponse(
				response.id(),
				response.name(),
				response.label(),
				response.applicationName(),
				response.extendsTableId(),
				response.extendsTableLabel(),
				response.storageName(),
				response.extendsTask(),
				response.numberPrefix(),
				response.groups(),
				visible
		);
	}

	@Transactional
	public TableResponse createTable(PlatformPrincipal principal, CreateTableRequest request) {
		requireAdmin(principal);
		CustomerInstance instance = instanceRepository.findById(principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		PlatformApplication application = findOrCreateApplication(instance, request.applicationName().trim());
		String tableName = Names.code(request.label());
		if (tableRepository.existsByApplicationIdAndName(application.getId(), tableName)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A table with this name already exists");
		}

		DataTable table = new DataTable();
		table.setId(UUID.randomUUID());
		table.setApplication(application);
		table.setName(tableName);
		table.setLabel(request.label().trim());
		table.setExtendsTable(resolveParent(instance, request.extendsTableId(), table.getId()));
		boolean extendsTask = table.getExtendsTable() != null && table.getExtendsTable().isExtendsTask();
		table.setExtendsTask(extendsTask);
		table.setTableKind(TableKind.CUSTOM);
		table.setNumberPrefix(extendsTask ? numberPrefix(request.numberPrefix()) : rejectPrefix(request.numberPrefix()));
		table.setStorageName("tbl_" + table.getId().toString().replace("-", ""));
		table.setCreatedAt(Instant.now());
		table.setGroups(new HashSet<>());
		PlatformGroup readers = findOrCreateGroup(instance, request.groupName().trim());
		table.getGroups().add(readers);
		tableRepository.save(table);
		accessService.allowGroup(table, readers, AccessOperation.CREATE, AccessOperation.READ, AccessOperation.WRITE);

		List<FieldDefinition> fields = buildFields(instance, table, request.fields(), 1);
		fieldRepository.saveAll(fields);
		saveChoices(fields, request.fields());
		physicalTableStore.create(table.getStorageName(), columnFields(table), instance.getId());
		if (extendsTask) {
			TaskCounter counter = new TaskCounter();
			counter.setTableId(table.getId());
			counter.setNextNumber(1001);
			taskCounterRepository.save(counter);
		}
		return toResponse(table);
	}

	@Transactional
	public UUID ensureTask(CustomerInstance instance) {
		PlatformApplication application = findOrCreateApplication(instance, "Platform");
		return tableRepository.findByApplicationIdAndName(application.getId(), "task")
				.map(DataTable::getId)
				.orElseGet(() -> createTask(application));
	}

	private UUID createTask(PlatformApplication application) {
		DataTable table = new DataTable();
		table.setId(UUID.randomUUID());
		table.setApplication(application);
		table.setName("task");
		table.setLabel("Task");
		table.setTableKind(TableKind.TASK);
		table.setExtendsTask(true);
		table.setNumberPrefix("TASK");
		table.setStorageName("tbl_" + table.getId().toString().replace("-", ""));
		table.setCreatedAt(Instant.now());
		table.setGroups(new HashSet<>());
		tableRepository.save(table);

		List<FieldDefinition> fields = List.of(
				taskColumn(table, "number", "Number", FieldType.TEXT, false, 1),
				taskChoice(table, "state", "State", true, 2, List.of("Open", "In progress", "Closed")),
				taskChoice(table, "priority", "Priority", false, 3, List.of("Low", "Moderate", "High", "Critical")),
				taskReference(table, "assignment_group", "Assignment group", ReferenceTarget.GROUP, 4),
				taskReference(table, "assigned_to", "Assigned to", ReferenceTarget.PERSON, 5),
				taskColumn(table, "short_description", "Short description", FieldType.TEXT, true, 6),
				taskColumn(table, "description", "Description", FieldType.TEXT, false, 7),
				taskReference(table, "opened_by", "Opened by", ReferenceTarget.PERSON, 8),
				taskReference(table, "opened_for", "Opened for", ReferenceTarget.PERSON, 9),
				taskColumn(table, "opened_at", "Opened at", FieldType.DATE_TIME, false, 10),
				taskColumn(table, "closed_at", "Closed at", FieldType.DATE_TIME, false, 11),
				taskReference(table, "parent", "Parent", ReferenceTarget.TASK, 12),
				taskJournal(table, "comments", "Comments", JournalKind.COMMENT, 13),
				taskJournal(table, "work_notes", "Work notes", JournalKind.WORK_NOTE, 14)
		);
		fieldRepository.saveAll(fields);
		saveChoiceRows(fields.get(1), List.of("Open", "In progress", "Closed"));
		saveChoiceRows(fields.get(2), List.of("Low", "Moderate", "High", "Critical"));
		physicalTableStore.create(table.getStorageName(), columnFields(table), application.getInstance().getId());
		TaskCounter counter = new TaskCounter();
		counter.setTableId(table.getId());
		counter.setNextNumber(1001);
		taskCounterRepository.save(counter);
		return table.getId();
	}

	private FieldDefinition taskColumn(DataTable table, String name, String label, FieldType type, boolean required, int position) {
		FieldDefinition field = new FieldDefinition();
		field.setId(UUID.randomUUID());
		field.setTable(table);
		field.setName(name);
		field.setLabel(label);
		field.setFieldType(type);
		field.setRequired(required);
		field.setPosition(position);
		field.setReferenceTarget(ReferenceTarget.TABLE);
		return field;
	}

	private FieldDefinition taskChoice(DataTable table, String name, String label, boolean required, int position, List<String> choices) {
		FieldDefinition field = taskColumn(table, name, label, FieldType.CHOICE, required, position);
		field.setChoices(jsonValues.writeList(choices));
		return field;
	}

	private FieldDefinition taskReference(DataTable table, String name, String label, ReferenceTarget target, int position) {
		FieldDefinition field = taskColumn(table, name, label, FieldType.REFERENCE, false, position);
		field.setReferenceTarget(target);
		return field;
	}

	private FieldDefinition taskJournal(DataTable table, String name, String label, JournalKind kind, int position) {
		FieldDefinition field = taskColumn(table, name, label, FieldType.JOURNAL, false, position);
		field.setJournalKind(kind);
		return field;
	}

	private void saveChoiceRows(FieldDefinition field, List<String> choices) {
		int position = 1;
		List<FieldChoice> rows = new ArrayList<>();
		for (String choice : choices) {
			FieldChoice row = new FieldChoice();
			row.setId(UUID.randomUUID());
			row.setField(field);
			row.setValue(choice);
			row.setLabel(choice);
			row.setPosition(position++);
			rows.add(row);
		}
		choiceRepository.saveAll(rows);
	}

	private String numberPrefix(String prefix) {
		if (prefix == null || !prefix.trim().matches("[A-Za-z]{2,6}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A number prefix is two to six letters");
		}
		return prefix.trim().toUpperCase();
	}

	private String rejectPrefix(String prefix) {
		if (prefix != null && !prefix.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only a table that extends Task has a number prefix");
		}
		return null;
	}

	@Transactional
	public TableResponse addFields(PlatformPrincipal principal, UUID tableId, AddFieldsRequest request) {
		requireAdmin(principal);
		DataTable table = tableInInstance(principal, tableId);
		int position = fieldRepository.findByTableIdOrderByPositionAsc(table.getId()).stream()
				.mapToInt(FieldDefinition::getPosition)
				.max()
				.orElse(0) + 1;
		List<FieldDefinition> fields = buildFields(table.getApplication().getInstance(), table, request.fields(), position);
		fieldRepository.saveAll(fields);
		saveChoices(fields, request.fields());
		for (FieldDefinition field : fields) {
			addColumn(table, field, new HashSet<>());
		}
		return toResponse(table);
	}

	@Transactional
	public void ensureFieldChoices(UUID tableId, String fieldName, List<String> choices) {
		FieldDefinition field = fieldRepository.findByTableIdOrderByPositionAsc(tableId).stream()
				.filter(item -> item.getName().equals(fieldName) && item.getFieldType() == FieldType.CHOICE)
				.findFirst()
				.orElse(null);
		if (field == null || choices == null || choices.isEmpty()) {
			return;
		}
		List<String> wanted = choices.stream().map(String::trim).filter(value -> !value.isBlank()).distinct().toList();
		List<FieldChoice> existing = choiceRepository.findForFields(List.of(field.getId()));
		Set<String> present = new HashSet<>();
		int position = 0;
		for (FieldChoice choice : existing) {
			present.add(choice.getValue());
			position = Math.max(position, choice.getPosition());
		}
		List<FieldChoice> missing = new ArrayList<>();
		for (String value : wanted) {
			if (present.contains(value)) {
				continue;
			}
			FieldChoice row = new FieldChoice();
			row.setId(UUID.randomUUID());
			row.setField(field);
			row.setValue(value);
			row.setLabel(value);
			row.setPosition(++position);
			missing.add(row);
			present.add(value);
		}
		if (missing.isEmpty() && present.containsAll(wanted)) {
			return;
		}
		if (!missing.isEmpty()) {
			choiceRepository.saveAll(missing);
		}
		field.setChoices(jsonValues.writeList(wanted));
		fieldRepository.save(field);
	}

	@Transactional(readOnly = true)
	public DataTable requireInInstance(PlatformPrincipal principal, UUID tableId) {
		DataTable table = tableRepository.findDetailed(tableId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
		if (!table.getApplication().getInstance().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found");
		}
		return table;
	}

	@Transactional(readOnly = true)
	public DataTable requireReadable(PlatformPrincipal principal, UUID tableId) {
		DataTable table = tableRepository.findDetailed(tableId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
		if (!table.getApplication().getInstance().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found");
		}
		moduleAccess.requireApplication(principal, table.getApplication().getName());
		if (!canRead(principal, table)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot open this table");
		}
		return table;
	}

	@Transactional(readOnly = true)
	public List<FieldDefinition> fieldsOf(DataTable table) {
		DataTable loaded = tableRepository.findDetailed(table.getId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
		List<FieldDefinition> fields = effective(loaded).stream().map(ResolvedField::field).toList();
		for (FieldDefinition field : fields) {
			if (field.getReferenceTable() != null) {
				field.getReferenceTable().getStorageName();
			}
		}
		return fields;
	}

	@Transactional(readOnly = true)
	public List<String> choiceValues(FieldDefinition field) {
		List<String> stored = choiceRepository.findForFields(List.of(field.getId())).stream()
				.map(FieldChoice::getValue)
				.toList();
		if (!stored.isEmpty()) {
			return stored;
		}
		return jsonValues.readList(field.getChoices());
	}

	private List<FieldDefinition> columnFields(DataTable table) {
		return effective(table).stream()
				.map(ResolvedField::field)
				.filter(field -> field.getFieldType() != FieldType.JOURNAL)
				.toList();
	}

	private void addColumn(DataTable table, FieldDefinition field, Set<UUID> seen) {
		if (!seen.add(table.getId())) {
			return;
		}
		physicalTableStore.addColumn(table.getStorageName(), field, table.getApplication().getInstance().getId());
		for (DataTable child : tableRepository.findByExtendsTable_Id(table.getId())) {
			addColumn(child, field, seen);
		}
	}

	private List<FieldDefinition> buildFields(
			CustomerInstance instance,
			DataTable table,
			List<CreateTableRequest.FieldRequest> requests,
			int startPosition
	) {
		List<FieldDefinition> fields = new ArrayList<>();
		Set<String> names = new HashSet<>();
		int position = startPosition;
		for (CreateTableRequest.FieldRequest request : requests) {
			fields.add(createField(instance, table, request, position, names));
			position++;
		}
		return fields;
	}

	private FieldDefinition createField(
			CustomerInstance instance,
			DataTable table,
			CreateTableRequest.FieldRequest request,
			int position,
			Set<String> names
	) {
		String name = columnName(request.label());
		if (!names.add(name)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Two fields resolve to the same name");
		}
		assertNameFree(table, name);
		List<String> choices = cleanedChoices(request);
		if (request.type() == FieldType.CHOICE && choices.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A choice field needs at least one option");
		}
		if (request.type() != FieldType.CHOICE && request.choices() != null && !request.choices().isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only a choice field has a list of values");
		}
		if (request.type() == FieldType.JOURNAL && request.journalKind() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A journal field is either comments or work notes");
		}
		if (request.type() != FieldType.JOURNAL && request.journalKind() != null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only a journal field records comments or work notes");
		}

		FieldDefinition field = new FieldDefinition();
		field.setId(UUID.randomUUID());
		field.setTable(table);
		field.setName(name);
		field.setLabel(request.label().trim());
		field.setFieldType(request.type());
		field.setRequired(request.required());
		field.setPosition(position);
		field.setHelpText(normalizeHelpText(request.helpText()));
		field.setJournalKind(request.type() == FieldType.JOURNAL ? request.journalKind() : null);
		if (request.type() == FieldType.REFERENCE && request.referenceTarget() == ReferenceTarget.PERSON) {
			field.setReferenceTarget(ReferenceTarget.PERSON);
		} else if (request.type() == FieldType.REFERENCE) {
			if (request.referenceTableId() == null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reference field needs a table in this instance");
			}
			field.setReferenceTable(tableInInstance(instance, request.referenceTableId()));
			field.setReferenceTarget(ReferenceTarget.TABLE);
		} else if (request.referenceTableId() != null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only a reference field points at another table");
		}
		if (request.type() == FieldType.CHOICE) {
			field.setChoices(jsonValues.writeList(choices));
		}
		return field;
	}

	private void saveChoices(List<FieldDefinition> fields, List<CreateTableRequest.FieldRequest> requests) {
		List<FieldChoice> rows = new ArrayList<>();
		for (int index = 0; index < fields.size(); index++) {
			FieldDefinition field = fields.get(index);
			if (field.getFieldType() != FieldType.CHOICE) {
				continue;
			}
			int position = 1;
			for (String choice : cleanedChoices(requests.get(index))) {
				FieldChoice row = new FieldChoice();
				row.setId(UUID.randomUUID());
				row.setField(field);
				row.setValue(choice);
				row.setLabel(choice);
				row.setPosition(position++);
				rows.add(row);
			}
		}
		choiceRepository.saveAll(rows);
	}

	private String normalizeHelpText(String helpText) {
		if (helpText == null) {
			return null;
		}
		String text = helpText.trim().replaceAll("\\s+", " ");
		if (text.isEmpty()) {
			return null;
		}
		if (text.length() > 500) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Help text must be 500 characters or fewer");
		}
		return text;
	}

	private List<String> cleanedChoices(CreateTableRequest.FieldRequest request) {
		if (request.type() != FieldType.CHOICE || request.choices() == null) {
			return List.of();
		}
		List<String> choices = request.choices().stream().map(String::trim).filter(value -> !value.isBlank()).toList();
		if (new HashSet<>(choices).size() != choices.size()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choices must be unique");
		}
		return choices;
	}

	private String columnName(String label) {
		String name = Names.code(label);
		if (name.length() > 63) {
			name = name.substring(0, 63);
		}
		if (RESERVED.contains(name)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The name " + name + " is reserved");
		}
		return name;
	}

	private void assertNameFree(DataTable table, String name) {
		DataTable current = table;
		Set<UUID> seen = new HashSet<>();
		while (current != null && seen.add(current.getId())) {
			rejectOwned(current, name);
			current = current.getExtendsTable();
		}
		rejectDescendants(table, name, new HashSet<>());
	}

	private void rejectOwned(DataTable table, String name) {
		for (FieldDefinition field : fieldRepository.findByTableIdOrderByPositionAsc(table.getId())) {
			if (field.getName().equals(name)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A field named " + name + " already exists on " + table.getLabel());
			}
		}
	}

	private void rejectDescendants(DataTable table, String name, Set<UUID> seen) {
		if (!seen.add(table.getId())) {
			return;
		}
		for (DataTable child : tableRepository.findByExtendsTable_Id(table.getId())) {
			rejectOwned(child, name);
			rejectDescendants(child, name, seen);
		}
	}

	private DataTable resolveParent(CustomerInstance instance, UUID extendsTableId, UUID newTableId) {
		if (extendsTableId == null) {
			return null;
		}
		if (extendsTableId.equals(newTableId)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A table cannot extend itself");
		}
		DataTable parent = tableInInstance(instance, extendsTableId);
		Set<UUID> seen = new HashSet<>();
		DataTable current = parent;
		while (current != null) {
			if (!seen.add(current.getId())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A table cannot extend itself");
			}
			current = current.getExtendsTable();
		}
		return parent;
	}

	private DataTable tableInInstance(CustomerInstance instance, UUID tableId) {
		DataTable table = tableRepository.findDetailed(tableId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a table in this instance"));
		if (!table.getApplication().getInstance().getId().equals(instance.getId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a table in this instance");
		}
		return table;
	}

	private DataTable tableInInstance(PlatformPrincipal principal, UUID tableId) {
		DataTable table = tableRepository.findDetailed(tableId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
		if (!table.getApplication().getInstance().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found");
		}
		return table;
	}

	private List<ResolvedField> effective(DataTable table) {
		List<DataTable> ancestors = new ArrayList<>();
		DataTable current = table.getExtendsTable();
		Set<UUID> seen = new HashSet<>();
		while (current != null && seen.add(current.getId())) {
			ancestors.add(current);
			current = current.getExtendsTable();
		}
		Collections.reverse(ancestors);
		List<ResolvedField> fields = new ArrayList<>();
		for (DataTable ancestor : ancestors) {
			for (FieldDefinition field : fieldRepository.findByTableIdOrderByPositionAsc(ancestor.getId())) {
				fields.add(new ResolvedField(field, true));
			}
		}
		for (FieldDefinition field : fieldRepository.findByTableIdOrderByPositionAsc(table.getId())) {
			fields.add(new ResolvedField(field, false));
		}
		return fields;
	}

	@Transactional(readOnly = true)
	public boolean canReadTable(PlatformPrincipal principal, UUID tableId) {
		return tableRepository.findDetailed(tableId)
				.filter(table -> table.getApplication().getInstance().getId().equals(principal.getInstanceId()))
				.map(table -> canRead(principal, table))
				.orElse(false);
	}

	private boolean canRead(PlatformPrincipal principal, DataTable table) {
		return accessService.can(principal, table, AccessOperation.READ);
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!"ADMIN".equals(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can create a table");
		}
	}

	private PlatformApplication findOrCreateApplication(CustomerInstance instance, String name) {
		String slug = Names.code(name);
		return applicationRepository.findByInstanceIdAndSlug(instance.getId(), slug)
				.orElseGet(() -> {
					PlatformApplication application = new PlatformApplication();
					application.setId(UUID.randomUUID());
					application.setInstance(instance);
					application.setName(name);
					application.setSlug(slug);
					application.setCreatedAt(Instant.now());
					return applicationRepository.save(application);
				});
	}

	private PlatformGroup findOrCreateGroup(CustomerInstance instance, String name) {
		return groupRepository.findByInstanceIdAndNameIgnoreCase(instance.getId(), name)
				.orElseGet(() -> {
					PlatformGroup group = new PlatformGroup();
					group.setId(UUID.randomUUID());
					group.setInstance(instance);
					group.setName(name);
					group.setCreatedAt(Instant.now());
					return groupRepository.save(group);
				});
	}

	private TableResponse toResponse(DataTable table) {
		List<ResolvedField> fields = effective(table);
		Map<UUID, List<String>> choices = new LinkedHashMap<>();
		List<UUID> choiceFields = fields.stream()
				.map(ResolvedField::field)
				.filter(field -> field.getFieldType() == FieldType.CHOICE)
				.map(FieldDefinition::getId)
				.toList();
		if (!choiceFields.isEmpty()) {
			for (FieldChoice choice : choiceRepository.findForFields(choiceFields)) {
				choices.computeIfAbsent(choice.getField().getId(), ignored -> new ArrayList<>()).add(choice.getValue());
			}
		}
		List<String> groups = table.getGroups().stream().map(PlatformGroup::getName).sorted().toList();
		List<TableResponse.FieldResponse> fieldResponses = fields.stream()
				.map(resolved -> {
					FieldDefinition field = resolved.field();
					DataTable reference = field.getReferenceTable();
					List<String> values = choices.get(field.getId());
					if (values == null || values.isEmpty()) {
						values = jsonValues.readList(field.getChoices());
					}
					return new TableResponse.FieldResponse(
							field.getName(),
							field.getLabel(),
							field.getFieldType(),
							field.isRequired(),
							values,
							reference == null ? null : reference.getId(),
							reference == null ? null : reference.getLabel(),
							field.getJournalKind(),
							field.getReferenceTarget(),
							resolved.inherited(),
							field.getHelpText()
					);
				})
				.toList();
		DataTable parent = table.getExtendsTable();
		return new TableResponse(
				table.getId(),
				table.getName(),
				table.getLabel(),
				table.getApplication().getName(),
				parent == null ? null : parent.getId(),
				parent == null ? null : parent.getLabel(),
				table.getStorageName(),
				table.isExtendsTask(),
				table.getNumberPrefix(),
				groups,
				fieldResponses
		);
	}

	private record ResolvedField(FieldDefinition field, boolean inherited) {
	}

}
