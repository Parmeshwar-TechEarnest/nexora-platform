package com.platform.catalog;

import com.platform.applications.ModuleAccess;
import com.platform.applications.PackageDocument;
import com.platform.auth.PlatformPrincipal;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessRule;
import com.platform.domain.AccessRuleRepository;
import com.platform.domain.AccessSubject;
import com.platform.domain.CatalogFulfillment;
import com.platform.domain.CatalogFulfillmentRepository;
import com.platform.domain.CatalogItem;
import com.platform.domain.CatalogItemRepository;
import com.platform.domain.CatalogQuestion;
import com.platform.domain.CatalogQuestionRepository;
import com.platform.domain.CustomerInstance;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import com.platform.domain.PlatformApplicationRepository;
import com.platform.domain.PlatformGroup;
import com.platform.domain.PlatformGroupRepository;
import com.platform.domain.RowCondition;
import com.platform.domain.ServiceCatalog;
import com.platform.domain.ServiceCatalogRepository;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ServiceCatalogService {

	private static final String APPLICATION = "Service Catalog";
	private static final String REQUEST = "Request";
	private static final String FULFILLMENT = "Fulfillment";

	private final ServiceCatalogRepository catalogRepository;
	private final CatalogItemRepository itemRepository;
	private final CatalogQuestionRepository questionRepository;
	private final CatalogFulfillmentRepository fulfillmentRepository;
	private final PlatformApplicationRepository applicationRepository;
	private final DataTableRepository tableRepository;
	private final PlatformGroupRepository groupRepository;
	private final AccessRuleRepository ruleRepository;
	private final CatalogService catalogService;
	private final AccessService accessService;
	private final RecordService recordService;
	private final JsonValues jsonValues;
	private final ModuleAccess moduleAccess;

	public ServiceCatalogService(
			ServiceCatalogRepository catalogRepository,
			CatalogItemRepository itemRepository,
			CatalogQuestionRepository questionRepository,
			CatalogFulfillmentRepository fulfillmentRepository,
			PlatformApplicationRepository applicationRepository,
			DataTableRepository tableRepository,
			PlatformGroupRepository groupRepository,
			AccessRuleRepository ruleRepository,
			CatalogService catalogService,
			AccessService accessService,
			RecordService recordService,
			JsonValues jsonValues,
			ModuleAccess moduleAccess
	) {
		this.catalogRepository = catalogRepository;
		this.itemRepository = itemRepository;
		this.questionRepository = questionRepository;
		this.fulfillmentRepository = fulfillmentRepository;
		this.applicationRepository = applicationRepository;
		this.tableRepository = tableRepository;
		this.groupRepository = groupRepository;
		this.ruleRepository = ruleRepository;
		this.catalogService = catalogService;
		this.accessService = accessService;
		this.recordService = recordService;
		this.jsonValues = jsonValues;
		this.moduleAccess = moduleAccess;
	}

	@Transactional
	public void install(PlatformPrincipal principal, CustomerInstance instance, String applicationCode, List<PackageDocument.CatalogSpec> catalogs) {
		if (catalogs == null || catalogs.isEmpty()) {
			return;
		}
		ensureTables(principal, instance);
		DataTable fulfillment = requireTable(instance, FULFILLMENT);
		Set<String> fieldNames = fieldNames(fulfillment);
		for (PackageDocument.CatalogSpec spec : catalogs) {
			ServiceCatalog catalog = catalogRepository
					.findByInstanceIdAndApplicationCodeAndName(instance.getId(), applicationCode, spec.name())
					.orElseGet(() -> saveCatalog(instance, applicationCode, spec.name()));
			for (PackageDocument.CatalogItemSpec itemSpec : spec.items()) {
				CatalogItem item = itemRepository.findByCatalogIdAndName(catalog.getId(), itemSpec.name())
						.orElseGet(() -> saveItem(catalog, itemSpec));
				applyTopic(item, itemSpec.topic());
				addQuestions(item, itemSpec.questions());
				addFulfillment(item, itemSpec.fulfillment(), fulfillment, fieldNames, instance);
			}
		}
	}

	@Transactional(readOnly = true)
	public List<CatalogListResponse> list(PlatformPrincipal principal) {
		List<CatalogListResponse> responses = new ArrayList<>();
		for (ServiceCatalog catalog : catalogRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId())) {
			if (catalog.getApplicationCode() != null && !moduleAccess.enabled(principal, catalog.getApplicationCode())) {
				continue;
			}
			responses.add(toResponse(catalog));
		}
		return responses;
	}

	@Transactional
	public CatalogSubmitResponse submit(PlatformPrincipal principal, UUID itemId, CatalogSubmitRequest request) {
		CatalogItem item = itemRepository.findById(itemId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog item not found"));
		ServiceCatalog catalog = item.getCatalog();
		if (!catalog.getInstance().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog item not found");
		}
		if (catalog.getApplicationCode() != null) {
			moduleAccess.require(principal, catalog.getApplicationCode());
		}
		List<CatalogQuestion> questions = questionRepository.findByItemIdOrderByPositionAsc(item.getId());
		String description = answers(questions, request.answers() == null ? Map.of() : request.answers());
		DataTable requestTable = requireTable(catalog.getInstance(), REQUEST);
		Map<String, String> requestValues = new LinkedHashMap<>();
		requestValues.put("short_description", item.getName());
		requestValues.put("description", description);
		requestValues.put("opened_for", principal.getUserId().toString());
		if (request.comment() != null && !request.comment().isBlank()) {
			requestValues.put("comments", request.comment().trim());
		}
		RecordResponse created = recordService.createGenerated(principal, requestTable.getId(), requestValues);
		List<CatalogSubmitResponse.TaskResponse> tasks = new ArrayList<>();
		DataTable fulfillmentTable = requireTable(catalog.getInstance(), FULFILLMENT);
		Map<String, String> answers = request.answers() == null ? Map.of() : request.answers();
		for (CatalogFulfillment fulfillment : fulfillmentRepository.findByItemIdOrderByPositionAsc(item.getId())) {
			PlatformGroup group = group(catalog.getInstance(), fulfillment.getAssignmentGroup());
			DataTable target = fulfillment.getTargetTable() == null || fulfillment.getTargetTable().isBlank()
					? fulfillmentTable
					: tableByLabel(catalog.getInstance(), fulfillment.getTargetTable());
			Map<String, String> values = new LinkedHashMap<>();
			values.put("short_description", fulfillment.getShortDescription());
			values.put("assignment_group", group.getId().toString());
			values.put("parent", created.id().toString());
			values.put("opened_for", principal.getUserId().toString());
			if (target != fulfillmentTable && !description.isBlank()) {
				values.put("description", description);
			}
			if ("Lifecycle event".equalsIgnoreCase(target.getLabel())) {
				enrichLifecycle(principal, catalog.getInstance(), values, answers);
			}
			RecordResponse task = recordService.createGenerated(principal, target.getId(), values);
			tasks.add(new CatalogSubmitResponse.TaskResponse(task.id(), task.values().get("number"), fulfillment.getShortDescription()));
		}
		return new CatalogSubmitResponse(created.id(), created.values().get("number"), tasks);
	}

	private void ensureTables(PlatformPrincipal principal, CustomerInstance instance) {
		if (findTable(instance, REQUEST) != null) {
			return;
		}
		UUID taskId = catalogService.ensureTask(instance);
		DataTable request = load(catalogService.createTable(principal, table(taskId, REQUEST, "REQ")).id());
		DataTable fulfillment = load(catalogService.createTable(principal, table(taskId, FULFILLMENT, "FFL")).id());
		Set<String> requestFields = fieldNames(request);
		for (AccessOperation operation : List.of(AccessOperation.CREATE, AccessOperation.READ, AccessOperation.WRITE)) {
			addRule(request, requestFields, operation, null, "EMPLOYEE", null);
			addRule(request, requestFields, operation, RowCondition.OPENED_FOR_ME, "EMPLOYEE", null);
		}
		fieldNames(fulfillment);
	}

	private CreateTableRequest table(UUID taskId, String label, String prefix) {
		return new CreateTableRequest(APPLICATION, label, "Catalog", taskId, prefix, List.of());
	}

	private void addQuestions(CatalogItem item, List<PackageDocument.QuestionSpec> questions) {
		Set<String> present = new HashSet<>();
		int position = 1;
		for (CatalogQuestion question : questionRepository.findByItemIdOrderByPositionAsc(item.getId())) {
			present.add(question.getLabel().toLowerCase(Locale.ROOT));
			position = Math.max(position, question.getPosition() + 1);
		}
		for (PackageDocument.QuestionSpec spec : questions == null ? List.<PackageDocument.QuestionSpec>of() : questions) {
			if (!present.add(spec.label().toLowerCase(Locale.ROOT))) {
				continue;
			}
			CatalogQuestion question = new CatalogQuestion();
			question.setId(UUID.randomUUID());
			question.setItem(item);
			question.setLabel(spec.label());
			question.setFieldType(spec.type());
			question.setRequired(spec.required());
			question.setChoices(spec.choices() == null || spec.choices().isEmpty() ? null : jsonValues.writeList(spec.choices()));
			question.setPosition(position++);
			questionRepository.save(question);
		}
	}

	private void addFulfillment(
			CatalogItem item,
			List<PackageDocument.FulfillmentSpec> specs,
			DataTable fulfillment,
			Set<String> fieldNames,
			CustomerInstance instance
	) {
		Set<String> present = new HashSet<>();
		int position = 1;
		for (CatalogFulfillment existing : fulfillmentRepository.findByItemIdOrderByPositionAsc(item.getId())) {
			present.add(existing.getShortDescription().toLowerCase(Locale.ROOT));
			position = Math.max(position, existing.getPosition() + 1);
		}
		for (PackageDocument.FulfillmentSpec spec : specs == null ? List.<PackageDocument.FulfillmentSpec>of() : specs) {
			PlatformGroup group = group(instance, spec.assignmentGroup());
			if (spec.targetTable() == null || spec.targetTable().isBlank()) {
				grantFulfillment(fulfillment, fieldNames, group);
			}
			if (!present.add(spec.shortDescription().toLowerCase(Locale.ROOT))) {
				continue;
			}
			CatalogFulfillment task = new CatalogFulfillment();
			task.setId(UUID.randomUUID());
			task.setItem(item);
			task.setShortDescription(spec.shortDescription());
			task.setAssignmentGroup(spec.assignmentGroup());
			task.setTargetTable(spec.targetTable() == null || spec.targetTable().isBlank() ? null : spec.targetTable().trim());
			task.setPosition(position++);
			fulfillmentRepository.save(task);
		}
	}

	private void grantFulfillment(DataTable table, Set<String> fieldNames, PlatformGroup group) {
		List<AccessRule> rules = ruleRepository.findForTable(table.getId());
		for (AccessOperation operation : List.of(AccessOperation.CREATE, AccessOperation.READ, AccessOperation.WRITE)) {
			boolean tableAllow = rules.stream().anyMatch(rule ->
					rule.getOperation() == operation
							&& rule.getDecision() == AccessDecision.ALLOW
							&& rule.getSubjectKind() == AccessSubject.GROUP
							&& rule.getRowCondition() == null
							&& rule.getFieldName() == null
							&& rule.getGroup() != null
							&& rule.getGroup().getId().equals(group.getId()));
			if (!tableAllow) {
				accessService.allowGroup(table, group, operation);
			}
			boolean rowAllow = rules.stream().anyMatch(rule ->
					rule.getOperation() == operation
							&& rule.getDecision() == AccessDecision.ALLOW
							&& rule.getSubjectKind() == AccessSubject.GROUP
							&& rule.getRowCondition() == RowCondition.ASSIGNMENT_GROUP
							&& rule.getGroup() != null
							&& rule.getGroup().getId().equals(group.getId()));
			if (!rowAllow && operation != AccessOperation.CREATE) {
				addRule(table, fieldNames, operation, RowCondition.ASSIGNMENT_GROUP, null, group.getId());
			}
		}
	}

	private void addRule(DataTable table, Set<String> fieldNames, AccessOperation operation, RowCondition condition, String role, UUID groupId) {
		accessService.add(table, new SaveAccessRuleRequest(
				operation,
				AccessDecision.ALLOW,
				role == null ? AccessSubject.GROUP : AccessSubject.ROLE,
				role,
				groupId,
				null,
				condition,
				null
		), fieldNames);
	}

	private String answers(List<CatalogQuestion> questions, Map<String, String> submitted) {
		Set<String> known = new HashSet<>();
		for (CatalogQuestion question : questions) {
			known.add(question.getLabel().toLowerCase(Locale.ROOT));
		}
		for (String label : submitted.keySet()) {
			if (!known.contains(label.toLowerCase(Locale.ROOT))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown question " + label);
			}
		}
		StringBuilder description = new StringBuilder();
		for (CatalogQuestion question : questions) {
			String value = "";
			for (Map.Entry<String, String> entry : submitted.entrySet()) {
				if (entry.getKey().equalsIgnoreCase(question.getLabel())) {
					value = entry.getValue() == null ? "" : entry.getValue().trim();
				}
			}
			if (value.isEmpty()) {
				if (question.isRequired()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, question.getLabel() + " is required");
				}
				continue;
			}
			checkAnswer(question, value);
			if (!description.isEmpty()) {
				description.append('\n');
			}
			description.append(question.getLabel()).append(": ").append(value);
		}
		return description.toString();
	}

	private void checkAnswer(CatalogQuestion question, String value) {
		switch (question.getFieldType()) {
			case NUMBER -> {
				if (!value.matches("-?\\d+(\\.\\d+)?")) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, question.getLabel() + " must be a number");
				}
			}
			case DATE -> {
				try {
					LocalDate.parse(value);
				} catch (DateTimeParseException exception) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, question.getLabel() + " must be a date");
				}
			}
			case BOOLEAN -> {
				if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, question.getLabel() + " must be true or false");
				}
			}
			case CHOICE -> {
				if (!jsonValues.readList(question.getChoices()).stream().anyMatch(choice -> choice.equals(value))) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, question.getLabel() + " must be one of the choices");
				}
			}
			default -> {
			}
		}
	}

	private CatalogListResponse toResponse(ServiceCatalog catalog) {
		List<CatalogListResponse.ItemResponse> items = new ArrayList<>();
		for (CatalogItem item : itemRepository.findByCatalogIdOrderByNameAsc(catalog.getId())) {
			List<CatalogListResponse.QuestionResponse> questions = questionRepository.findByItemIdOrderByPositionAsc(item.getId()).stream()
					.map(question -> new CatalogListResponse.QuestionResponse(
							question.getLabel(),
							question.getFieldType().name(),
							question.isRequired(),
							jsonValues.readList(question.getChoices())
					))
					.toList();
			List<String> tasks = fulfillmentRepository.findByItemIdOrderByPositionAsc(item.getId()).stream()
					.map(CatalogFulfillment::getShortDescription)
					.toList();
			items.add(new CatalogListResponse.ItemResponse(
					item.getId(),
					item.getName(),
					item.getDetail(),
					item.getTopic(),
					questions,
					tasks
			));
		}
		return new CatalogListResponse(catalog.getId(), catalog.getName(), catalog.getApplicationCode(), items);
	}

	private ServiceCatalog saveCatalog(CustomerInstance instance, String applicationCode, String name) {
		ServiceCatalog catalog = new ServiceCatalog();
		catalog.setId(UUID.randomUUID());
		catalog.setInstance(instance);
		catalog.setApplicationCode(applicationCode);
		catalog.setName(name);
		catalog.setCreatedAt(Instant.now());
		return catalogRepository.save(catalog);
	}

	private CatalogItem saveItem(ServiceCatalog catalog, PackageDocument.CatalogItemSpec spec) {
		CatalogItem item = new CatalogItem();
		item.setId(UUID.randomUUID());
		item.setCatalog(catalog);
		item.setName(spec.name());
		item.setDetail(spec.detail() == null ? "" : spec.detail());
		item.setTopic(blankToNull(spec.topic()));
		item.setCreatedAt(Instant.now());
		return itemRepository.save(item);
	}

	private void applyTopic(CatalogItem item, String topic) {
		String next = blankToNull(topic);
		if (next == null && item.getTopic() == null) {
			return;
		}
		if (next != null && next.equals(item.getTopic())) {
			return;
		}
		item.setTopic(next);
		itemRepository.save(item);
	}

	private static String blankToNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}

	private void enrichLifecycle(
			PlatformPrincipal principal,
			CustomerInstance instance,
			Map<String, String> values,
			Map<String, String> answers
	) {
		putAnswer(values, answers, "job", "New job", "Job");
		putAnswer(values, answers, "department", "New department", "Department");
		putAnswer(values, answers, "location", "New location", "Location");
		putAnswer(values, answers, "start_date", "Effective from", "Start date", "Leave start", "Last working day");
		DataTable profile = findHrTable(instance, "Employee profile");
		if (profile == null) {
			return;
		}
		String openedFor = values.getOrDefault("opened_for", "");
		if (openedFor.isBlank()) {
			return;
		}
		for (RecordResponse row : recordService.list(principal, profile.getId())) {
			if (!openedFor.equals(row.values().getOrDefault("opened_for", ""))) {
				continue;
			}
			String manager = row.values().getOrDefault("manager", "");
			if (!manager.isBlank()) {
				values.putIfAbsent("manager", manager);
			}
			return;
		}
	}

	private void putAnswer(Map<String, String> values, Map<String, String> answers, String field, String... labels) {
		for (String label : labels) {
			for (Map.Entry<String, String> entry : answers.entrySet()) {
				if (entry.getKey().equalsIgnoreCase(label) && entry.getValue() != null && !entry.getValue().isBlank()) {
					values.putIfAbsent(field, entry.getValue().trim());
					return;
				}
			}
		}
	}

	private DataTable findHrTable(CustomerInstance instance, String label) {
		for (DataTable table : tableRepository.findForInstance(instance.getId())) {
			if (label.equalsIgnoreCase(table.getLabel())
					&& table.getApplication() != null
					&& "HR Service Delivery".equals(table.getApplication().getName())) {
				return table;
			}
		}
		return null;
	}

	private DataTable tableByLabel(CustomerInstance instance, String label) {
		for (DataTable table : tableRepository.findForInstance(instance.getId())) {
			if (label.equalsIgnoreCase(table.getLabel())) {
				return table;
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown table " + label);
	}

	private DataTable requireTable(CustomerInstance instance, String label) {
		DataTable table = findTable(instance, label);
		if (table == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog tables are not installed");
		}
		return table;
	}

	private DataTable findTable(CustomerInstance instance, String label) {
		return applicationRepository.findByInstanceIdAndSlug(instance.getId(), Names.code(APPLICATION))
				.flatMap(application -> tableRepository.findByApplicationIdAndName(application.getId(), Names.code(label)))
				.orElse(null);
	}

	private DataTable load(UUID id) {
		return tableRepository.findDetailed(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
	}

	private Set<String> fieldNames(DataTable table) {
		Set<String> names = new HashSet<>();
		for (FieldDefinition field : catalogService.fieldsOf(table)) {
			names.add(field.getName());
		}
		return names;
	}

	private PlatformGroup group(CustomerInstance instance, String name) {
		return groupRepository.findByInstanceIdAndNameIgnoreCase(instance.getId(), name)
				.orElseGet(() -> {
					PlatformGroup created = new PlatformGroup();
					created.setId(UUID.randomUUID());
					created.setInstance(instance);
					created.setName(name);
					created.setCreatedAt(Instant.now());
					return groupRepository.save(created);
				});
	}

}
