package com.platform.updates;

import com.platform.applications.PackageDocument;
import com.platform.auth.PlatformPrincipal;
import com.platform.behavior.BehaviorService;
import com.platform.catalog.AccessRuleResponse;
import com.platform.catalog.AccessService;
import com.platform.catalog.AddFieldsRequest;
import com.platform.catalog.CatalogService;
import com.platform.catalog.CreateTableRequest;
import com.platform.catalog.FormLayoutResponse;
import com.platform.catalog.JsonValues;
import com.platform.catalog.LayoutService;
import com.platform.catalog.ListLayoutResponse;
import com.platform.catalog.Names;
import com.platform.catalog.SaveAccessRuleRequest;
import com.platform.catalog.SaveFormRequest;
import com.platform.catalog.SaveListRequest;
import com.platform.catalog.ServiceCatalogService;
import com.platform.properties.PropertyService;
import com.platform.catalog.TableResponse;
import com.platform.domain.AccessSubject;
import com.platform.domain.BehaviorDefinition;
import com.platform.domain.BehaviorDefinitionRepository;
import com.platform.domain.BehaviorKind;
import com.platform.domain.CatalogFulfillment;
import com.platform.domain.CatalogFulfillmentRepository;
import com.platform.domain.CatalogItem;
import com.platform.domain.CatalogItemRepository;
import com.platform.domain.CatalogQuestion;
import com.platform.domain.CatalogQuestionRepository;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import com.platform.domain.PlatformGroup;
import com.platform.domain.PlatformGroupRepository;
import com.platform.domain.ServiceCatalog;
import com.platform.domain.ServiceCatalogRepository;
import com.platform.domain.UpdateKind;
import com.platform.domain.UpdateSet;
import com.platform.domain.UpdateSetChange;
import com.platform.domain.UpdateSetChangeRepository;
import com.platform.domain.UpdateSetRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class UpdateSetService {

	private static final TypeReference<List<UpdatePayloads.AccessChange>> ACCESS_LIST = new TypeReference<>() {
	};

	private final UpdateSetRepository setRepository;
	private final UpdateSetChangeRepository changeRepository;
	private final CustomerInstanceRepository instanceRepository;
	private final DataTableRepository tableRepository;
	private final PlatformGroupRepository groupRepository;
	private final BehaviorDefinitionRepository definitionRepository;
	private final ServiceCatalogRepository catalogRepository;
	private final CatalogItemRepository itemRepository;
	private final CatalogQuestionRepository questionRepository;
	private final CatalogFulfillmentRepository fulfillmentRepository;
	private final CatalogService catalogService;
	private final LayoutService layoutService;
	private final AccessService accessService;
	private final BehaviorService behaviorService;
	private final ServiceCatalogService serviceCatalogService;
	private final JsonValues jsonValues;
	private final JsonMapper json;
	private final PropertyService propertyService;

	public UpdateSetService(
			UpdateSetRepository setRepository,
			UpdateSetChangeRepository changeRepository,
			CustomerInstanceRepository instanceRepository,
			DataTableRepository tableRepository,
			PlatformGroupRepository groupRepository,
			BehaviorDefinitionRepository definitionRepository,
			ServiceCatalogRepository catalogRepository,
			CatalogItemRepository itemRepository,
			CatalogQuestionRepository questionRepository,
			CatalogFulfillmentRepository fulfillmentRepository,
			CatalogService catalogService,
			LayoutService layoutService,
			AccessService accessService,
			BehaviorService behaviorService,
			ServiceCatalogService serviceCatalogService,
			JsonValues jsonValues,
			JsonMapper json,
			PropertyService propertyService
	) {
		this.setRepository = setRepository;
		this.changeRepository = changeRepository;
		this.instanceRepository = instanceRepository;
		this.tableRepository = tableRepository;
		this.groupRepository = groupRepository;
		this.definitionRepository = definitionRepository;
		this.catalogRepository = catalogRepository;
		this.itemRepository = itemRepository;
		this.questionRepository = questionRepository;
		this.fulfillmentRepository = fulfillmentRepository;
		this.catalogService = catalogService;
		this.layoutService = layoutService;
		this.accessService = accessService;
		this.behaviorService = behaviorService;
		this.serviceCatalogService = serviceCatalogService;
		this.jsonValues = jsonValues;
		this.json = json;
		this.propertyService = propertyService;
	}

	@Transactional
	public UpdateSetResponse create(PlatformPrincipal principal, CreateUpdateSetRequest request) {
		requireAdmin(principal);
		CustomerInstance instance = instance(principal);
		UpdateSet set = new UpdateSet();
		set.setId(UUID.randomUUID());
		set.setClient(instance.getClient());
		set.setSource(instance);
		set.setName(request.name().trim());
		set.setCreatedAt(Instant.now());
		setRepository.save(set);
		return toResponse(set, List.of());
	}

	@Transactional(readOnly = true)
	public List<UpdateSetResponse> list(PlatformPrincipal principal) {
		requireAdmin(principal);
		CustomerInstance instance = instance(principal);
		return setRepository.findByClient_IdOrderByCreatedAtAsc(instance.getClient().getId()).stream()
				.map(set -> toResponse(set, changeRepository.findByUpdateSet_IdOrderByPositionAsc(set.getId())))
				.toList();
	}

	@Transactional(readOnly = true)
	public UpdateSetResponse get(PlatformPrincipal principal, UUID id) {
		requireAdmin(principal);
		UpdateSet set = owned(principal, id);
		return toResponse(set, changeRepository.findByUpdateSet_IdOrderByPositionAsc(set.getId()));
	}

	@Transactional
	public UpdateSetResponse capture(PlatformPrincipal principal, UUID id) {
		requireAdmin(principal);
		UpdateSet set = owned(principal, id);
		if (!set.getSource().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Capture an update set from the instance that owns it");
		}
		List<Pending> pending = snapshot(principal);
		changeRepository.deleteByUpdateSetId(set.getId());
		UpdateSet managed = setRepository.findById(set.getId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Update set not found"));
		List<UpdateSetChange> stored = new ArrayList<>();
		int position = 1;
		for (Pending change : pending) {
			stored.add(store(managed, change.kind(), change.target(), change.detail(), position++));
		}
		return toResponse(managed, stored);
	}

	@Transactional
	public UpdateSetResponse captureFlow(
			PlatformPrincipal principal,
			UUID updateSetId,
			String setName,
			BehaviorDefinition definition
	) {
		requireAdmin(principal);
		if (definition == null || definition.getInstance() == null
				|| !definition.getInstance().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Flow is not on this instance");
		}
		if (definition.getKind() != BehaviorKind.FLOW) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only flows can be exported as journey changes");
		}
		PackageDocument.FlowSpec flow = read(definition.getDetail(), PackageDocument.FlowSpec.class);
		if (flow == null || flow.steps() == null || flow.steps().isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This flow has no steps to export");
		}
		String target = flow.name() == null || flow.name().isBlank() ? definition.getName() : flow.name().trim();
		List<BehaviorDefinition> notifications = definitionRepository.findByInstanceIdAndKindOrderByNameAsc(
				principal.getInstanceId(),
				BehaviorKind.NOTIFICATION
		);
		List<PackageDocument.NotificationSpec> used = notificationsFor(flow, notifications);
		String detail = json.writeValueAsString(new UpdatePayloads.FlowChange(definition.getApplicationCode(), flow, used));

		UpdateSet set;
		if (updateSetId != null) {
			set = owned(principal, updateSetId);
			if (!set.getSource().getId().equals(principal.getInstanceId())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Capture an update set from the instance that owns it");
			}
		} else {
			CustomerInstance instance = instance(principal);
			String name = setName == null || setName.isBlank()
					? "Journey " + target
					: setName.trim();
			set = new UpdateSet();
			set.setId(UUID.randomUUID());
			set.setClient(instance.getClient());
			set.setSource(instance);
			set.setName(name);
			set.setCreatedAt(Instant.now());
			setRepository.save(set);
		}

		List<UpdateSetChange> current = changeRepository.findByUpdateSet_IdOrderByPositionAsc(set.getId());
		for (UpdateSetChange change : current) {
			if (change.getKind() == UpdateKind.FLOW && change.getTarget().equalsIgnoreCase(target)) {
				changeRepository.delete(change);
			}
		}
		List<UpdateSetChange> remaining = changeRepository.findByUpdateSet_IdOrderByPositionAsc(set.getId());
		int position = remaining.stream().mapToInt(UpdateSetChange::getPosition).max().orElse(0) + 1;
		store(set, UpdateKind.FLOW, target, detail, position);
		return toResponse(set, changeRepository.findByUpdateSet_IdOrderByPositionAsc(set.getId()));
	}

	@Transactional
	public UpdateSetResponse addChange(PlatformPrincipal principal, UUID id, AddChangeRequest request) {
		requireAdmin(principal);
		UpdateSet set = owned(principal, id);
		if (!set.getSource().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Capture an update set from the instance that owns it");
		}
		UpdateKind kind;
		try {
			kind = UpdateKind.valueOf(request.kind().trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A change is a dictionary, form, list, access rule, flow, or catalog");
		}
		List<UpdateSetChange> current = changeRepository.findByUpdateSet_IdOrderByPositionAsc(set.getId());
		int position = current.stream().mapToInt(UpdateSetChange::getPosition).max().orElse(0) + 1;
		store(set, kind, request.target().trim(), request.detail(), position);
		return toResponse(set, changeRepository.findByUpdateSet_IdOrderByPositionAsc(set.getId()));
	}

	@Transactional
	public UpdateSetResponse importSet(PlatformPrincipal principal, UUID id) {
		requireAdmin(principal);
		UpdateSet set = owned(principal, id);
		String sourceName = set.getSource().getName();
		List<UpdateSetChange> changes = changeRepository.findByUpdateSet_IdOrderByPositionAsc(set.getId());
		List<Prepared> prepared = prepare(changes, principal.getInstanceId());
		for (Prepared change : prepared) {
			apply(principal, instance(principal), change);
		}
		return new UpdateSetResponse(
				set.getId(),
				set.getName(),
				sourceName,
				changes.stream().map(change -> new UpdateSetResponse.ChangeResponse(change.getKind().name(), change.getTarget())).toList()
		);
	}

	private List<Pending> snapshot(PlatformPrincipal principal) {
		List<Pending> pending = new ArrayList<>();
		for (DataTable table : tableRepository.findForInstance(principal.getInstanceId())) {
			String application = table.getApplication().getName();
			if (application == null || application.equalsIgnoreCase("Platform") || application.equalsIgnoreCase("Service Catalog")) {
				continue;
			}
			TableResponse response = catalogService.getTable(principal, table.getId());
			pending.add(new Pending(UpdateKind.DICTIONARY, response.label(), json.writeValueAsString(dictionary(response))));
			FormLayoutResponse form = layoutService.form(principal, table.getId());
			pending.add(new Pending(UpdateKind.FORM, response.label(), json.writeValueAsString(form)));
			ListLayoutResponse list = layoutService.list(principal, table.getId());
			pending.add(new Pending(UpdateKind.LIST, response.label(), json.writeValueAsString(list)));
			List<UpdatePayloads.AccessChange> rules = accessService.list(table).stream().map(this::accessChange).toList();
			pending.add(new Pending(UpdateKind.ACCESS, response.label(), json.writeValueAsString(rules)));
		}
		List<BehaviorDefinition> notifications = definitionRepository.findByInstanceIdAndKindOrderByNameAsc(principal.getInstanceId(), BehaviorKind.NOTIFICATION);
		for (BehaviorDefinition definition : definitionRepository.findByInstanceIdAndKindOrderByNameAsc(principal.getInstanceId(), BehaviorKind.FLOW)) {
			PackageDocument.FlowSpec flow = read(definition.getDetail(), PackageDocument.FlowSpec.class);
			if (flow.table() == null || flow.table().isBlank() || flow.steps() == null || flow.steps().isEmpty()) {
				continue;
			}
			List<PackageDocument.NotificationSpec> used = notificationsFor(flow, notifications);
			pending.add(new Pending(
					UpdateKind.FLOW,
					flow.name(),
					json.writeValueAsString(new UpdatePayloads.FlowChange(definition.getApplicationCode(), flow, used))
			));
		}
		for (ServiceCatalog catalog : catalogRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId())) {
			pending.add(new Pending(
					UpdateKind.CATALOG,
					catalog.getName(),
					json.writeValueAsString(new UpdatePayloads.CatalogChange(catalog.getApplicationCode(), catalogSpec(catalog)))
			));
		}
		for (var property : propertyService.list(principal)) {
			pending.add(new Pending(
					UpdateKind.PROPERTY,
					property.name(),
					json.writeValueAsString(new UpdatePayloads.PropertyChange(property.name(), property.value(), property.description()))
			));
		}
		return pending;
	}

	private UpdatePayloads.DictionaryChange dictionary(TableResponse table) {
		String groupName = table.groups().isEmpty() ? "Employees" : table.groups().get(0);
		List<UpdatePayloads.FieldChange> fields = new ArrayList<>();
		for (TableResponse.FieldResponse field : table.fields()) {
			if (field.inherited() || field.type() == FieldType.REFERENCE) {
				continue;
			}
			fields.add(new UpdatePayloads.FieldChange(
					field.label(),
					field.type(),
					field.required(),
					field.choices() == null ? List.of() : field.choices(),
					field.journalKind()
			));
		}
		return new UpdatePayloads.DictionaryChange(
				table.applicationName(),
				table.label(),
				table.extendsTask(),
				table.numberPrefix(),
				groupName,
				fields
		);
	}

	private UpdatePayloads.AccessChange accessChange(AccessRuleResponse rule) {
		return new UpdatePayloads.AccessChange(
				rule.operation(),
				rule.decision(),
				rule.subjectKind(),
				rule.roleName(),
				rule.groupName(),
				rule.fieldName(),
				rule.rowCondition(),
				rule.rowCondition() != null ? null : rule.conditions()
		);
	}

	private List<PackageDocument.NotificationSpec> notificationsFor(PackageDocument.FlowSpec flow, List<BehaviorDefinition> notifications) {
		List<PackageDocument.NotificationSpec> used = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (PackageDocument.StepSpec step : flow.steps()) {
			if (step.notification() == null || step.notification().isBlank() || !seen.add(step.notification().toLowerCase(Locale.ROOT))) {
				continue;
			}
			for (BehaviorDefinition definition : notifications) {
				if (definition.getName().equalsIgnoreCase(step.notification())) {
					used.add(read(definition.getDetail(), PackageDocument.NotificationSpec.class));
				}
			}
		}
		return used;
	}

	private PackageDocument.CatalogSpec catalogSpec(ServiceCatalog catalog) {
		List<PackageDocument.CatalogItemSpec> items = new ArrayList<>();
		for (CatalogItem item : itemRepository.findByCatalogIdOrderByNameAsc(catalog.getId())) {
			List<PackageDocument.QuestionSpec> questions = new ArrayList<>();
			for (CatalogQuestion question : questionRepository.findByItemIdOrderByPositionAsc(item.getId())) {
				questions.add(new PackageDocument.QuestionSpec(
						question.getLabel(),
						question.getFieldType(),
						question.isRequired(),
						jsonValues.readList(question.getChoices()),
						question.getReferenceTable()
				));
			}
			List<PackageDocument.FulfillmentSpec> fulfillment = new ArrayList<>();
			for (CatalogFulfillment task : fulfillmentRepository.findByItemIdOrderByPositionAsc(item.getId())) {
				fulfillment.add(new PackageDocument.FulfillmentSpec(task.getShortDescription(), task.getAssignmentGroup()));
			}
			items.add(new PackageDocument.CatalogItemSpec(item.getName(), item.getDetail(), questions, fulfillment, item.getTopic()));
		}
		return new PackageDocument.CatalogSpec(catalog.getName(), items);
	}

	private List<Prepared> prepare(List<UpdateSetChange> changes, UUID instanceId) {
		Set<String> coming = new HashSet<>();
		for (UpdateSetChange change : changes) {
			if (change.getKind() == UpdateKind.DICTIONARY) {
				UpdatePayloads.DictionaryChange dictionary = read(change.getDetail(), UpdatePayloads.DictionaryChange.class);
				coming.add(Names.code(change.getTarget()));
				if (dictionary.label() != null) {
					coming.add(Names.code(dictionary.label()));
				}
			}
		}
		List<Prepared> prepared = new ArrayList<>();
		for (UpdateSetChange change : changes) {
			switch (change.getKind()) {
				case DICTIONARY -> prepared.add(new Prepared(change.getKind(), change.getTarget(), read(change.getDetail(), UpdatePayloads.DictionaryChange.class)));
				case FORM -> {
					requireKnown(change.getTarget(), coming, instanceId);
					prepared.add(new Prepared(change.getKind(), change.getTarget(), read(change.getDetail(), SaveFormRequest.class)));
				}
				case LIST -> {
					requireKnown(change.getTarget(), coming, instanceId);
					prepared.add(new Prepared(change.getKind(), change.getTarget(), read(change.getDetail(), SaveListRequest.class)));
				}
				case ACCESS -> {
					requireKnown(change.getTarget(), coming, instanceId);
					prepared.add(new Prepared(change.getKind(), change.getTarget(), read(change.getDetail(), ACCESS_LIST)));
				}
				case FLOW -> {
					UpdatePayloads.FlowChange flow = read(change.getDetail(), UpdatePayloads.FlowChange.class);
					if (flow.flow() != null) {
						requireKnown(flow.flow().table(), coming, instanceId);
						if (flow.flow().steps() != null) {
							for (PackageDocument.StepSpec step : flow.flow().steps()) {
								requireKnown(step.taskTable(), coming, instanceId);
							}
						}
					}
					prepared.add(new Prepared(change.getKind(), change.getTarget(), flow));
				}
				case CATALOG -> prepared.add(new Prepared(change.getKind(), change.getTarget(), read(change.getDetail(), UpdatePayloads.CatalogChange.class)));
				case PROPERTY -> prepared.add(new Prepared(change.getKind(), change.getTarget(), read(change.getDetail(), UpdatePayloads.PropertyChange.class)));
			}
		}
		return prepared;
	}

	private void apply(PlatformPrincipal principal, CustomerInstance instance, Prepared change) {
		switch (change.kind()) {
			case DICTIONARY -> applyDictionary(principal, (UpdatePayloads.DictionaryChange) change.payload());
			case FORM -> layoutService.saveForm(principal, requireTable(principal.getInstanceId(), change.target()).getId(), (SaveFormRequest) change.payload());
			case LIST -> layoutService.saveList(principal, requireTable(principal.getInstanceId(), change.target()).getId(), (SaveListRequest) change.payload());
			case ACCESS -> applyAccess(instance, requireTable(principal.getInstanceId(), change.target()), castAccess(change.payload()));
			case FLOW -> applyFlow(instance, (UpdatePayloads.FlowChange) change.payload());
			case CATALOG -> applyCatalog(principal, instance, (UpdatePayloads.CatalogChange) change.payload());
			case PROPERTY -> {
				UpdatePayloads.PropertyChange property = (UpdatePayloads.PropertyChange) change.payload();
				propertyService.apply(instance.getId(), property.name(), property.value(), property.description());
			}
		}
	}

	private void applyDictionary(PlatformPrincipal principal, UpdatePayloads.DictionaryChange dictionary) {
		String label = dictionary.label() == null ? "" : dictionary.label().trim();
		if (label.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A table needs a name");
		}
		DataTable existing = findTable(principal.getInstanceId(), label);
		List<CreateTableRequest.FieldRequest> fields = fieldRequests(dictionary.fields());
		if (existing == null) {
			String groupName = dictionary.groupName() == null || dictionary.groupName().isBlank() ? "Employees" : dictionary.groupName().trim();
			UUID parent = dictionary.extendsTask() ? catalogService.ensureTask(instance(principal)) : null;
			catalogService.createTable(principal, new CreateTableRequest(
					dictionary.applicationName(),
					label,
					groupName,
					parent,
					dictionary.extendsTask() ? dictionary.numberPrefix() : null,
					fields
			));
			return;
		}
		Set<String> present = new HashSet<>();
		for (FieldDefinition field : catalogService.fieldsOf(existing)) {
			present.add(field.getName());
		}
		List<CreateTableRequest.FieldRequest> missing = new ArrayList<>();
		for (CreateTableRequest.FieldRequest field : fields) {
			if (!present.contains(Names.code(field.label()))) {
				missing.add(field);
			}
		}
		if (!missing.isEmpty()) {
			catalogService.addFields(principal, existing.getId(), new AddFieldsRequest(missing));
		}
	}

	private List<CreateTableRequest.FieldRequest> fieldRequests(List<UpdatePayloads.FieldChange> fields) {
		List<CreateTableRequest.FieldRequest> requests = new ArrayList<>();
		if (fields == null) {
			return requests;
		}
		for (UpdatePayloads.FieldChange field : fields) {
			if (field.label() == null || field.label().isBlank() || field.type() == null || field.type() == FieldType.REFERENCE) {
				continue;
			}
			requests.add(new CreateTableRequest.FieldRequest(
					field.label().trim(),
					field.type(),
					field.required(),
					field.choices() == null ? List.of() : field.choices(),
					null,
					field.journalKind(),
					null
			));
		}
		return requests;
	}

	private void applyAccess(CustomerInstance instance, DataTable table, List<UpdatePayloads.AccessChange> rules) {
		if (rules == null) {
			return;
		}
		Set<String> fieldNames = new HashSet<>();
		for (FieldDefinition field : catalogService.fieldsOf(table)) {
			fieldNames.add(field.getName());
		}
		List<AccessRuleResponse> current = new ArrayList<>(accessService.list(table));
		for (UpdatePayloads.AccessChange rule : rules) {
			if (current.stream().anyMatch(existing -> same(existing, rule))) {
				continue;
			}
			UUID groupId = null;
			if (rule.subjectKind() == AccessSubject.GROUP) {
				groupId = group(instance, rule.groupName()).getId();
			}
			AccessRuleResponse saved = accessService.add(table, new SaveAccessRuleRequest(
					rule.operation(),
					rule.decision(),
					rule.subjectKind(),
					rule.roleName(),
					groupId,
					rule.fieldName(),
					rule.rowCondition(),
					rule.rowCondition() != null ? null : rule.conditions()
			), fieldNames);
			current.add(saved);
		}
	}

	private void applyFlow(CustomerInstance instance, UpdatePayloads.FlowChange change) {
		if (change.flow() == null || change.applicationCode() == null || change.applicationCode().isBlank()) {
			return;
		}
		List<PackageDocument.NotificationSpec> notifications = change.notifications() == null ? List.of() : change.notifications();
		behaviorService.install(instance, change.applicationCode(), new PackageDocument(
				List.of(),
				List.of(),
				List.of(),
				List.of(change.flow()),
				notifications,
				List.of(),
				List.of(),
				List.of()
		));
	}

	private void applyCatalog(PlatformPrincipal principal, CustomerInstance instance, UpdatePayloads.CatalogChange change) {
		if (change.catalog() == null || change.applicationCode() == null || change.applicationCode().isBlank()) {
			return;
		}
		PackageDocument.CatalogSpec catalog = change.catalog();
		List<PackageDocument.CatalogItemSpec> items = catalog.items() == null ? List.of() : catalog.items();
		serviceCatalogService.install(principal, instance, change.applicationCode(), List.of(new PackageDocument.CatalogSpec(catalog.name(), items)));
	}

	private boolean same(AccessRuleResponse rule, UpdatePayloads.AccessChange change) {
		return rule.operation() == change.operation()
				&& rule.decision() == change.decision()
				&& rule.subjectKind() == change.subjectKind()
				&& text(rule.roleName()).equalsIgnoreCase(text(change.roleName()))
				&& text(rule.groupName()).equalsIgnoreCase(text(change.groupName()))
				&& text(rule.fieldName()).equals(text(change.fieldName()))
				&& rule.rowCondition() == change.rowCondition();
	}

	private void requireKnown(String label, Set<String> coming, UUID instanceId) {
		if (label == null || label.isBlank()) {
			return;
		}
		if (coming.contains(Names.code(label)) || findTable(instanceId, label) != null) {
			return;
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The table " + label.trim() + " does not exist on this instance");
	}

	private DataTable requireTable(UUID instanceId, String label) {
		DataTable table = findTable(instanceId, label);
		if (table == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The table " + label.trim() + " does not exist on this instance");
		}
		return table;
	}

	private DataTable findTable(UUID instanceId, String label) {
		String code = Names.code(label);
		for (DataTable table : tableRepository.findForInstance(instanceId)) {
			if (table.getName().equals(code) || table.getLabel().equalsIgnoreCase(label.trim())) {
				return table;
			}
		}
		return null;
	}

	private PlatformGroup group(CustomerInstance instance, String name) {
		String groupName = name == null ? "" : name.trim();
		if (groupName.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a group");
		}
		return groupRepository.findByInstanceIdAndNameIgnoreCase(instance.getId(), groupName)
				.orElseGet(() -> {
					PlatformGroup created = new PlatformGroup();
					created.setId(UUID.randomUUID());
					created.setInstance(instance);
					created.setName(groupName);
					created.setCreatedAt(Instant.now());
					return groupRepository.save(created);
				});
	}

	private UpdateSetChange store(UpdateSet set, UpdateKind kind, String target, String detail, int position) {
		UpdateSetChange change = new UpdateSetChange();
		change.setId(UUID.randomUUID());
		change.setUpdateSet(set);
		change.setKind(kind);
		change.setTarget(target);
		change.setDetail(detail);
		change.setPosition(position);
		return changeRepository.save(change);
	}

	private UpdateSet owned(PlatformPrincipal principal, UUID id) {
		UpdateSet set = setRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Update set not found"));
		CustomerInstance instance = instance(principal);
		if (!set.getClient().getId().equals(instance.getClient().getId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An update set from another customer is refused");
		}
		return set;
	}

	private CustomerInstance instance(PlatformPrincipal principal) {
		CustomerInstance instance = instanceRepository.findById(principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		if (instance.getClient() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This instance has no customer");
		}
		return instance;
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!"ADMIN".equals(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can move configuration");
		}
	}

	private UpdateSetResponse toResponse(UpdateSet set, List<UpdateSetChange> changes) {
		return new UpdateSetResponse(
				set.getId(),
				set.getName(),
				set.getSource().getName(),
				changes.stream().map(change -> new UpdateSetResponse.ChangeResponse(change.getKind().name(), change.getTarget())).toList()
		);
	}

	private <T> T read(String detail, Class<T> type) {
		try {
			return json.readValue(detail, type);
		} catch (RuntimeException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This update set change cannot be read");
		}
	}

	private <T> T read(String detail, TypeReference<T> type) {
		try {
			return json.readValue(detail, type);
		} catch (RuntimeException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This update set change cannot be read");
		}
	}

	@SuppressWarnings("unchecked")
	private List<UpdatePayloads.AccessChange> castAccess(Object payload) {
		return (List<UpdatePayloads.AccessChange>) payload;
	}

	private String text(String value) {
		return value == null ? "" : value.trim();
	}

	private record Pending(UpdateKind kind, String target, String detail) {
	}

	private record Prepared(UpdateKind kind, String target, Object payload) {
	}

}
