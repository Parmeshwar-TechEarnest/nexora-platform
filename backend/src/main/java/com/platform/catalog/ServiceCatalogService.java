package com.platform.catalog;

import com.platform.applications.ModuleAccess;
import com.platform.applications.PackageDocument;
import com.platform.auth.PlatformPrincipal;
import com.platform.behavior.BehaviorService;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessRule;
import com.platform.domain.AccessRuleRepository;
import com.platform.domain.AccessSubject;
import com.platform.domain.CatalogCategory;
import com.platform.domain.CatalogCategoryRepository;
import com.platform.domain.CatalogFulfillment;
import com.platform.domain.CatalogFulfillmentRepository;
import com.platform.domain.CatalogItem;
import com.platform.domain.CatalogItemAvailability;
import com.platform.domain.CatalogItemAvailabilityRepository;
import com.platform.domain.CatalogItemRepository;
import com.platform.domain.CatalogItemVariableSet;
import com.platform.domain.CatalogItemVariableSetRepository;
import com.platform.domain.CatalogOrderGuide;
import com.platform.domain.CatalogOrderGuideItem;
import com.platform.domain.CatalogOrderGuideItemRepository;
import com.platform.domain.CatalogOrderGuideRepository;
import com.platform.domain.CatalogProducerMapping;
import com.platform.domain.CatalogProducerMappingRepository;
import com.platform.domain.CatalogQuestion;
import com.platform.domain.CatalogQuestionRepository;
import com.platform.domain.CatalogRecordProducer;
import com.platform.domain.CatalogRecordProducerRepository;
import com.platform.domain.CatalogRequestAnswer;
import com.platform.domain.CatalogRequestAnswerRepository;
import com.platform.domain.CatalogVariableSet;
import com.platform.domain.CatalogVariableSetQuestion;
import com.platform.domain.CatalogVariableSetQuestionRepository;
import com.platform.domain.CatalogVariableSetRepository;
import com.platform.domain.CustomerInstance;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import com.platform.domain.PlatformApplicationRepository;
import com.platform.domain.PlatformGroup;
import com.platform.domain.PlatformGroupRepository;
import com.platform.domain.PlatformUserRepository;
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
	private final CatalogCategoryRepository categoryRepository;
	private final CatalogItemAvailabilityRepository availabilityRepository;
	private final CatalogQuestionRepository questionRepository;
	private final CatalogRequestAnswerRepository answerRepository;
	private final CatalogVariableSetRepository variableSetRepository;
	private final CatalogVariableSetQuestionRepository variableSetQuestionRepository;
	private final CatalogItemVariableSetRepository itemVariableSetRepository;
	private final CatalogRecordProducerRepository producerRepository;
	private final CatalogProducerMappingRepository producerMappingRepository;
	private final CatalogOrderGuideRepository orderGuideRepository;
	private final CatalogOrderGuideItemRepository orderGuideItemRepository;
	private final CatalogFulfillmentRepository fulfillmentRepository;
	private final PlatformApplicationRepository applicationRepository;
	private final DataTableRepository tableRepository;
	private final PlatformGroupRepository groupRepository;
	private final PlatformUserRepository userRepository;
	private final AccessRuleRepository ruleRepository;
	private final CatalogService catalogService;
	private final AccessService accessService;
	private final RecordService recordService;
	private final PhysicalTableStore physicalTableStore;
	private final JsonValues jsonValues;
	private final ModuleAccess moduleAccess;
	private final CatalogItemUiPolicyService itemUiPolicyService;
	private final BehaviorService behaviorService;

	public ServiceCatalogService(
			ServiceCatalogRepository catalogRepository,
			CatalogItemRepository itemRepository,
			CatalogCategoryRepository categoryRepository,
			CatalogItemAvailabilityRepository availabilityRepository,
			CatalogQuestionRepository questionRepository,
			CatalogRequestAnswerRepository answerRepository,
			CatalogVariableSetRepository variableSetRepository,
			CatalogVariableSetQuestionRepository variableSetQuestionRepository,
			CatalogItemVariableSetRepository itemVariableSetRepository,
			CatalogRecordProducerRepository producerRepository,
			CatalogProducerMappingRepository producerMappingRepository,
			CatalogOrderGuideRepository orderGuideRepository,
			CatalogOrderGuideItemRepository orderGuideItemRepository,
			CatalogFulfillmentRepository fulfillmentRepository,
			PlatformApplicationRepository applicationRepository,
			DataTableRepository tableRepository,
			PlatformGroupRepository groupRepository,
			PlatformUserRepository userRepository,
			AccessRuleRepository ruleRepository,
			CatalogService catalogService,
			AccessService accessService,
			RecordService recordService,
			PhysicalTableStore physicalTableStore,
			JsonValues jsonValues,
			ModuleAccess moduleAccess,
			CatalogItemUiPolicyService itemUiPolicyService,
			BehaviorService behaviorService
	) {
		this.catalogRepository = catalogRepository;
		this.itemRepository = itemRepository;
		this.categoryRepository = categoryRepository;
		this.availabilityRepository = availabilityRepository;
		this.questionRepository = questionRepository;
		this.answerRepository = answerRepository;
		this.variableSetRepository = variableSetRepository;
		this.variableSetQuestionRepository = variableSetQuestionRepository;
		this.itemVariableSetRepository = itemVariableSetRepository;
		this.producerRepository = producerRepository;
		this.producerMappingRepository = producerMappingRepository;
		this.orderGuideRepository = orderGuideRepository;
		this.orderGuideItemRepository = orderGuideItemRepository;
		this.fulfillmentRepository = fulfillmentRepository;
		this.applicationRepository = applicationRepository;
		this.tableRepository = tableRepository;
		this.groupRepository = groupRepository;
		this.userRepository = userRepository;
		this.ruleRepository = ruleRepository;
		this.catalogService = catalogService;
		this.accessService = accessService;
		this.recordService = recordService;
		this.physicalTableStore = physicalTableStore;
		this.jsonValues = jsonValues;
		this.moduleAccess = moduleAccess;
		this.itemUiPolicyService = itemUiPolicyService;
		this.behaviorService = behaviorService;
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
		Set<UUID> groupIds = new HashSet<>(groupRepository.findIdsForMember(principal.getUserId(), principal.getInstanceId()));
		List<CatalogListResponse> responses = new ArrayList<>();
		for (ServiceCatalog catalog : catalogRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId())) {
			if (catalog.getApplicationCode() != null && !moduleAccess.enabled(principal, catalog.getApplicationCode())) {
				continue;
			}
			responses.add(toResponse(catalog, principal, groupIds, false));
		}
		return responses;
	}

	@Transactional(readOnly = true)
	public CatalogAdminResponse adminList(PlatformPrincipal principal) {
		requireAdmin(principal);
		List<CatalogAdminResponse.CatalogAdmin> catalogs = new ArrayList<>();
		for (ServiceCatalog catalog : catalogRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId())) {
			Map<UUID, CatalogCategory> categories = categoriesById(catalog.getId());
			List<CatalogAdminResponse.ItemAdmin> items = new ArrayList<>();
			for (CatalogItem item : itemRepository.findByCatalogIdOrderByNameAsc(catalog.getId())) {
				items.add(toItemAdmin(item, categories));
			}
			catalogs.add(new CatalogAdminResponse.CatalogAdmin(
					catalog.getId(),
					catalog.getName(),
					catalog.getApplicationCode(),
					categoryResponses(catalog.getId()),
					items
			));
		}
		return new CatalogAdminResponse(catalogs);
	}

	@Transactional
	public CatalogAdminResponse.CatalogAdmin saveCategories(
			PlatformPrincipal principal,
			UUID catalogId,
			CatalogCategoryRequest request
	) {
		requireAdmin(principal);
		ServiceCatalog catalog = requireCatalog(principal, catalogId);
		List<CatalogCategoryRequest.CategorySpec> specs = request.categories() == null ? List.of() : request.categories();
		Map<UUID, CatalogCategory> existing = categoriesById(catalog.getId());
		Set<UUID> keep = new HashSet<>();
		Set<String> names = new HashSet<>();
		int position = 1;
		for (CatalogCategoryRequest.CategorySpec spec : specs) {
			String name = spec.name() == null ? "" : spec.name().trim();
			if (name.isEmpty() || name.length() > 200) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a category name");
			}
			if (!names.add(name.toLowerCase(Locale.ROOT))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category names must be unique");
			}
			CatalogCategory category;
			if (spec.id() != null) {
				category = existing.get(spec.id());
				if (category == null) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown category");
				}
			} else {
				category = new CatalogCategory();
				category.setId(UUID.randomUUID());
				category.setInstanceId(principal.getInstanceId());
				category.setCatalog(catalog);
				category.setCreatedAt(Instant.now());
			}
			category.setName(name);
			category.setDetail(spec.detail() == null ? "" : spec.detail().trim());
			category.setPosition(spec.position() == null ? position : Math.max(1, spec.position()));
			categoryRepository.save(category);
			keep.add(category.getId());
			position++;
		}
		for (CatalogCategory category : existing.values()) {
			if (keep.contains(category.getId())) {
				continue;
			}
			for (CatalogItem item : itemRepository.findByCatalogIdOrderByNameAsc(catalog.getId())) {
				if (category.getId().equals(item.getCategoryId())) {
					item.setCategoryId(null);
					itemRepository.save(item);
				}
			}
			categoryRepository.delete(category);
		}
		Map<UUID, CatalogCategory> refreshed = categoriesById(catalog.getId());
		List<CatalogAdminResponse.ItemAdmin> items = itemRepository.findByCatalogIdOrderByNameAsc(catalog.getId()).stream()
				.map(item -> toItemAdmin(item, refreshed))
				.toList();
		return new CatalogAdminResponse.CatalogAdmin(
				catalog.getId(),
				catalog.getName(),
				catalog.getApplicationCode(),
				categoryResponses(catalog.getId()),
				items
		);
	}

	@Transactional
	public CatalogAdminResponse.ItemAdmin saveItemMeta(
			PlatformPrincipal principal,
			UUID itemId,
			CatalogItemMetaRequest request
	) {
		requireAdmin(principal);
		CatalogItem item = requireItem(principal, itemId);
		String name = request.name().trim();
		if (name.isEmpty() || name.length() > 200) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter an item name");
		}
		itemRepository.findByCatalogIdAndName(item.getCatalog().getId(), name)
				.filter(other -> !other.getId().equals(item.getId()))
				.ifPresent(other -> {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An item named " + name + " already exists");
				});
		UUID categoryId = request.categoryId();
		if (categoryId != null) {
			CatalogCategory category = categoryRepository.findByIdAndInstanceId(categoryId, principal.getInstanceId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a category on this catalog"));
			if (!category.getCatalog().getId().equals(item.getCatalog().getId())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a category on this catalog");
			}
		}
		String topic = blankToNull(request.topic());
		if (topic != null && topic.length() > 80) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Keep the topic under 80 characters");
		}
		item.setName(name);
		item.setDetail(request.detail() == null ? "" : request.detail().trim());
		item.setTopic(topic);
		item.setCategoryId(categoryId);
		itemRepository.save(item);
		return toItemAdmin(item, categoriesById(item.getCatalog().getId()));
	}

	@Transactional
	public CatalogAdminResponse.ItemAdmin saveAvailability(
			PlatformPrincipal principal,
			UUID itemId,
			CatalogAvailabilityRequest request
	) {
		requireAdmin(principal);
		CatalogItem item = requireItem(principal, itemId);
		List<CatalogAvailabilityRequest.RuleSpec> specs = request.rules() == null ? List.of() : request.rules();
		availabilityRepository.deleteByItemId(item.getId());
		availabilityRepository.flush();
		Instant now = Instant.now();
		for (CatalogAvailabilityRequest.RuleSpec spec : specs) {
			String kind = spec.subjectKind() == null ? "" : spec.subjectKind().trim().toUpperCase(Locale.ROOT);
			CatalogItemAvailability row = new CatalogItemAvailability();
			row.setId(UUID.randomUUID());
			row.setInstanceId(principal.getInstanceId());
			row.setItemId(item.getId());
			row.setSubjectKind(kind);
			row.setCreatedAt(now);
			if ("ROLE".equals(kind)) {
				String role = spec.role() == null ? "" : spec.role().trim().toUpperCase(Locale.ROOT);
				if (role.isEmpty() || role.length() > 50) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a role for availability");
				}
				row.setRoleName(role);
				row.setGroupId(null);
			} else if ("GROUP".equals(kind)) {
				if (spec.groupId() == null || !groupRepository.existsByIdAndInstanceId(spec.groupId(), principal.getInstanceId())) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a group for availability");
				}
				row.setRoleName(null);
				row.setGroupId(spec.groupId());
			} else {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Availability is by role or group");
			}
			availabilityRepository.save(row);
		}
		return toItemAdmin(item, categoriesById(item.getCatalog().getId()));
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
		Set<UUID> groupIds = new HashSet<>(groupRepository.findIdsForMember(principal.getUserId(), principal.getInstanceId()));
		if (!isAvailable(item.getId(), principal, groupIds)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This catalog item is not available to you");
		}
		List<EffectiveVariable> questions = effectiveVariables(item.getId());
		Map<String, String> answers = request.answers() == null ? Map.of() : request.answers();
		PolicyView policies = itemUiPolicyService.view(item.getId(), answers);
		List<AnsweredVariable> answered = collectAnswers(catalog.getInstance(), questions, answers, policies);
		String description = flattenAnswers(answered);
		DataTable requestTable = requireTable(catalog.getInstance(), REQUEST);
		Map<String, String> requestValues = new LinkedHashMap<>();
		requestValues.put("short_description", item.getName());
		requestValues.put("description", description);
		requestValues.put("opened_for", principal.getUserId().toString());
		if (request.comment() != null && !request.comment().isBlank()) {
			requestValues.put("comments", request.comment().trim());
		}
		RecordResponse created = recordService.createGenerated(principal, requestTable.getId(), requestValues);
		behaviorService.startMatching(principal, requestTable, created.id(), "CATALOG_SUBMIT");
		storeAnswers(catalog.getInstance().getId(), created.id(), item.getId(), answered);
		CatalogSubmitResponse.ProducedRecord produced = null;
		CatalogRecordProducer producer = producerRepository.findById(item.getId()).orElse(null);
		if (producer != null) {
			DataTable target = tableByLabel(catalog.getInstance(), producer.getTargetTable());
			if (!target.isExtendsTask()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Record producer target must extend Task");
			}
			Map<String, String> values = producerValues(
					principal,
					item,
					target,
					producerMappingRepository.findByItemIdOrderByPositionAsc(item.getId()),
					answered,
					description,
					request.comment()
			);
			values.putIfAbsent("opened_for", principal.getUserId().toString());
			if (fieldNames(target).contains("parent")) {
				values.putIfAbsent("parent", created.id().toString());
			}
			RecordResponse producedRecord = recordService.createGenerated(principal, target.getId(), values);
			behaviorService.startMatching(principal, target, producedRecord.id(), "CATALOG_SUBMIT");
			produced = new CatalogSubmitResponse.ProducedRecord(
					target.getId(),
					target.getLabel(),
					producedRecord.id(),
					producedRecord.values().get("number")
			);
		}
		List<CatalogSubmitResponse.TaskResponse> tasks = new ArrayList<>();
		if (producer == null) {
			DataTable fulfillmentTable = requireTable(catalog.getInstance(), FULFILLMENT);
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
				behaviorService.startMatching(principal, target, task.id(), "CATALOG_SUBMIT");
				tasks.add(new CatalogSubmitResponse.TaskResponse(task.id(), task.values().get("number"), fulfillment.getShortDescription()));
			}
		}
		return new CatalogSubmitResponse(created.id(), created.values().get("number"), tasks, produced);
	}

	@Transactional(readOnly = true)
	public List<CatalogOrderGuideResponse> listOrderGuides(PlatformPrincipal principal) {
		return orderGuideRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.map(this::toOrderGuideResponse)
				.toList();
	}

	@Transactional
	public CatalogOrderGuideResponse saveOrderGuide(PlatformPrincipal principal, CatalogOrderGuideRequest request) {
		requireAdmin(principal);
		String name = request.name().trim();
		List<UUID> itemIds = request.itemIds() == null ? List.of() : request.itemIds();
		if (itemIds.size() < 2) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An order guide needs at least two catalog items");
		}
		Set<UUID> seen = new HashSet<>();
		List<CatalogItem> items = new ArrayList<>();
		for (UUID itemId : itemIds) {
			if (!seen.add(itemId)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Catalog item attached more than once");
			}
			items.add(requireItem(principal, itemId));
		}
		UUID sharedSetId = null;
		if (request.sharedSetId() != null) {
			CatalogVariableSet set = variableSetRepository.findByIdAndInstanceId(request.sharedSetId(), principal.getInstanceId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Variable set not found"));
			sharedSetId = set.getId();
		}
		CatalogOrderGuide guide;
		if (request.id() != null) {
			guide = orderGuideRepository.findByIdAndInstanceId(request.id(), principal.getInstanceId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order guide not found"));
			orderGuideRepository.findByInstanceIdAndNameIgnoreCase(principal.getInstanceId(), name)
					.filter(existing -> !existing.getId().equals(guide.getId()))
					.ifPresent(existing -> {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An order guide named " + name + " already exists");
					});
			guide.setName(name);
			guide.setDetail(request.detail() == null ? "" : request.detail().trim());
			guide.setSharedSetId(sharedSetId);
			orderGuideRepository.save(guide);
			orderGuideItemRepository.deleteByGuideId(guide.getId());
			orderGuideItemRepository.flush();
		} else {
			orderGuideRepository.findByInstanceIdAndNameIgnoreCase(principal.getInstanceId(), name)
					.ifPresent(existing -> {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An order guide named " + name + " already exists");
					});
			guide = new CatalogOrderGuide();
			guide.setId(UUID.randomUUID());
			guide.setInstanceId(principal.getInstanceId());
			guide.setName(name);
			guide.setDetail(request.detail() == null ? "" : request.detail().trim());
			guide.setSharedSetId(sharedSetId);
			guide.setCreatedAt(Instant.now());
			orderGuideRepository.save(guide);
		}
		int position = 1;
		for (CatalogItem item : items) {
			CatalogOrderGuideItem link = new CatalogOrderGuideItem();
			link.setGuideId(guide.getId());
			link.setItemId(item.getId());
			link.setPosition(position++);
			orderGuideItemRepository.save(link);
		}
		return toOrderGuideResponse(guide);
	}

	@Transactional
	public CatalogOrderGuideSubmitResponse submitOrderGuide(
			PlatformPrincipal principal,
			UUID guideId,
			CatalogOrderGuideSubmitRequest request
	) {
		CatalogOrderGuide guide = orderGuideRepository.findByIdAndInstanceId(guideId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order guide not found"));
		List<CatalogOrderGuideItem> links = orderGuideItemRepository.findByGuideIdOrderByPositionAsc(guide.getId());
		if (links.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Order guide has no items");
		}
		Set<UUID> allowed = new HashSet<>();
		for (CatalogOrderGuideItem link : links) {
			allowed.add(link.getItemId());
		}
		List<UUID> selected = request.itemIds() == null || request.itemIds().isEmpty()
				? links.stream().map(CatalogOrderGuideItem::getItemId).toList()
				: request.itemIds();
		if (selected.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select at least one catalog item");
		}
		Set<UUID> picked = new HashSet<>();
		for (UUID itemId : selected) {
			if (!allowed.contains(itemId)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Item is not part of this order guide");
			}
			if (!picked.add(itemId)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Catalog item selected more than once");
			}
		}
		Map<String, String> answers = request.answers() == null ? Map.of() : request.answers();
		if (guide.getSharedSetId() != null) {
			List<EffectiveVariable> shared = sharedSetVariables(guide.getSharedSetId());
			collectAnswers(requireItem(principal, selected.getFirst()).getCatalog().getInstance(), shared, answers, new PolicyView(Set.of(), Set.of(), Set.of()));
		}
		List<CatalogOrderGuideSubmitResponse.Entry> results = new ArrayList<>();
		for (UUID itemId : selected) {
			CatalogItem item = requireItem(principal, itemId);
			Map<String, String> filtered = filterAnswers(effectiveVariables(itemId), answers);
			CatalogSubmitResponse result = submit(principal, itemId, new CatalogSubmitRequest(filtered, request.comment()));
			results.add(new CatalogOrderGuideSubmitResponse.Entry(item.getId(), item.getName(), result));
		}
		return new CatalogOrderGuideSubmitResponse(guide.getId(), results);
	}

	@Transactional
	public CatalogVariableResponse replaceVariables(PlatformPrincipal principal, UUID itemId, CatalogVariableRequest request) {
		requireAdmin(principal);
		CatalogItem item = requireItem(principal, itemId);
		List<CatalogVariableRequest.VariableSpec> specs = request.variables() == null ? List.of() : request.variables();
		validateVariableSpecs(specs);
		questionRepository.deleteByItemId(item.getId());
		questionRepository.flush();
		int position = 1;
		for (CatalogVariableRequest.VariableSpec spec : specs) {
			CatalogQuestion question = new CatalogQuestion();
			question.setId(UUID.randomUUID());
			question.setItem(item);
			question.setLabel(spec.label().trim());
			question.setFieldType(spec.type());
			question.setRequired(spec.required());
			if (spec.type() == FieldType.CHOICE) {
				List<String> choices = spec.choices() == null
						? List.of()
						: spec.choices().stream().map(String::trim).filter(choice -> !choice.isBlank()).toList();
				question.setChoices(jsonValues.writeList(choices));
			} else {
				question.setChoices(null);
			}
			question.setReferenceTable(spec.type() == FieldType.REFERENCE && spec.referenceTable() != null
					? spec.referenceTable().trim()
					: null);
			question.setPosition(position++);
			questionRepository.save(question);
		}
		return new CatalogVariableResponse(item.getId(), toQuestionResponses(effectiveVariables(item.getId())));
	}

	@Transactional(readOnly = true)
	public List<CatalogVariableSetResponse> listVariableSets(PlatformPrincipal principal) {
		return variableSetRepository.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.map(this::toVariableSetResponse)
				.toList();
	}

	@Transactional
	public CatalogVariableSetResponse saveVariableSet(PlatformPrincipal principal, CatalogVariableSetRequest request) {
		requireAdmin(principal);
		List<CatalogVariableRequest.VariableSpec> specs = request.variables() == null ? List.of() : request.variables();
		validateVariableSpecs(specs);
		String name = request.name().trim();
		CatalogVariableSet set;
		if (request.id() != null) {
			set = variableSetRepository.findByIdAndInstanceId(request.id(), principal.getInstanceId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Variable set not found"));
			variableSetRepository.findByInstanceIdAndNameIgnoreCase(principal.getInstanceId(), name)
					.filter(existing -> !existing.getId().equals(set.getId()))
					.ifPresent(existing -> {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A variable set named " + name + " already exists");
					});
			set.setName(name);
			variableSetRepository.save(set);
			variableSetQuestionRepository.deleteByVariableSetId(set.getId());
			variableSetQuestionRepository.flush();
		} else {
			variableSetRepository.findByInstanceIdAndNameIgnoreCase(principal.getInstanceId(), name)
					.ifPresent(existing -> {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A variable set named " + name + " already exists");
					});
			set = new CatalogVariableSet();
			set.setId(UUID.randomUUID());
			set.setInstanceId(principal.getInstanceId());
			set.setName(name);
			set.setCreatedAt(Instant.now());
			variableSetRepository.save(set);
		}
		int position = 1;
		for (CatalogVariableRequest.VariableSpec spec : specs) {
			CatalogVariableSetQuestion question = new CatalogVariableSetQuestion();
			question.setId(UUID.randomUUID());
			question.setVariableSet(set);
			question.setLabel(spec.label().trim());
			question.setFieldType(spec.type());
			question.setRequired(spec.required());
			if (spec.type() == FieldType.CHOICE) {
				List<String> choices = spec.choices() == null
						? List.of()
						: spec.choices().stream().map(String::trim).filter(choice -> !choice.isBlank()).toList();
				question.setChoices(jsonValues.writeList(choices));
			} else {
				question.setChoices(null);
			}
			question.setReferenceTable(spec.type() == FieldType.REFERENCE && spec.referenceTable() != null
					? spec.referenceTable().trim()
					: null);
			question.setPosition(position++);
			variableSetQuestionRepository.save(question);
		}
		return toVariableSetResponse(set);
	}

	@Transactional
	public CatalogItemSetsResponse replaceItemVariableSets(PlatformPrincipal principal, UUID itemId, CatalogItemSetsRequest request) {
		requireAdmin(principal);
		CatalogItem item = requireItem(principal, itemId);
		List<UUID> setIds = request.setIds() == null ? List.of() : request.setIds();
		Set<UUID> seen = new HashSet<>();
		for (UUID setId : setIds) {
			if (!seen.add(setId)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Variable set attached more than once");
			}
			variableSetRepository.findByIdAndInstanceId(setId, principal.getInstanceId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Variable set not found"));
		}
		itemVariableSetRepository.deleteByItemId(item.getId());
		itemVariableSetRepository.flush();
		int position = 1;
		for (UUID setId : setIds) {
			CatalogItemVariableSet link = new CatalogItemVariableSet();
			link.setItemId(item.getId());
			link.setSetId(setId);
			link.setPosition(position++);
			itemVariableSetRepository.save(link);
		}
		return new CatalogItemSetsResponse(item.getId(), List.copyOf(setIds), toQuestionResponses(effectiveVariables(item.getId())));
	}

	@Transactional(readOnly = true)
	public CatalogProducerResponse getProducer(PlatformPrincipal principal, UUID itemId) {
		CatalogItem item = requireItem(principal, itemId);
		CatalogRecordProducer producer = producerRepository.findById(item.getId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Record producer not configured"));
		return toProducerResponse(item.getId(), producer);
	}

	@Transactional
	public CatalogProducerResponse saveProducer(PlatformPrincipal principal, UUID itemId, CatalogProducerRequest request) {
		requireAdmin(principal);
		CatalogItem item = requireItem(principal, itemId);
		String targetLabel = request.targetTable().trim();
		DataTable target = tableByLabel(item.getCatalog().getInstance(), targetLabel);
		if (!target.isExtendsTask()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Record producer target must extend Task");
		}
		Set<String> fields = fieldNames(target);
		List<CatalogProducerRequest.MappingSpec> mappings = request.mappings() == null ? List.of() : request.mappings();
		if (mappings.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Record producer needs at least one field mapping");
		}
		Set<String> targets = new HashSet<>();
		for (CatalogProducerRequest.MappingSpec mapping : mappings) {
			String kind = mapping.sourceKind().trim().toUpperCase(Locale.ROOT);
			if (!Set.of("VARIABLE", "CONSTANT", "OPENED_FOR", "ITEM_NAME", "COMMENT", "ANSWERS").contains(kind)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown mapping source " + mapping.sourceKind());
			}
			if (("VARIABLE".equals(kind) || "CONSTANT".equals(kind)) && (mapping.sourceValue() == null || mapping.sourceValue().isBlank())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, kind + " mappings need a source value");
			}
			String field = mapping.targetField().trim();
			if (!fields.contains(field)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown target field " + field);
			}
			if (!targets.add(field)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target field " + field + " is mapped more than once");
			}
		}
		CatalogRecordProducer producer = producerRepository.findById(item.getId()).orElseGet(CatalogRecordProducer::new);
		producer.setItemId(item.getId());
		producer.setTargetTable(target.getLabel());
		producerRepository.save(producer);
		producerMappingRepository.deleteByItemId(item.getId());
		producerMappingRepository.flush();
		int position = 1;
		for (CatalogProducerRequest.MappingSpec mapping : mappings) {
			CatalogProducerMapping row = new CatalogProducerMapping();
			row.setId(UUID.randomUUID());
			row.setItemId(item.getId());
			row.setSourceKind(mapping.sourceKind().trim().toUpperCase(Locale.ROOT));
			row.setSourceValue(mapping.sourceValue() == null || mapping.sourceValue().isBlank() ? null : mapping.sourceValue().trim());
			row.setTargetField(mapping.targetField().trim());
			row.setPosition(position++);
			producerMappingRepository.save(row);
		}
		return toProducerResponse(item.getId(), producer);
	}

	@Transactional(readOnly = true)
	public CatalogAnswerResponse listAnswers(PlatformPrincipal principal, UUID requestId) {
		List<CatalogRequestAnswer> rows = answerRepository
				.findByInstanceIdAndRequestRecordIdOrderByCreatedAtAsc(principal.getInstanceId(), requestId);
		if (rows.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog answers not found");
		}
		UUID itemId = rows.getFirst().getItemId();
		List<CatalogAnswerResponse.Answer> variables = rows.stream()
				.map(row -> new CatalogAnswerResponse.Answer(row.getQuestionLabel(), row.getFieldType(), row.getValue()))
				.toList();
		return new CatalogAnswerResponse(requestId, itemId, variables);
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
			question.setReferenceTable(blankToNull(spec.referenceTable()));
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

	private List<EffectiveVariable> effectiveVariables(UUID itemId) {
		List<EffectiveVariable> effective = new ArrayList<>();
		Set<String> labels = new HashSet<>();
		for (CatalogItemVariableSet link : itemVariableSetRepository.findByItemIdOrderByPositionAsc(itemId)) {
			for (CatalogVariableSetQuestion question : variableSetQuestionRepository.findByVariableSetIdOrderByPositionAsc(link.getSetId())) {
				if (!labels.add(question.getLabel().toLowerCase(Locale.ROOT))) {
					continue;
				}
				effective.add(new EffectiveVariable(
						question.getLabel(),
						question.getFieldType(),
						question.isRequired(),
						question.getChoices(),
						question.getReferenceTable()
				));
			}
		}
		for (CatalogQuestion question : questionRepository.findByItemIdOrderByPositionAsc(itemId)) {
			if (!labels.add(question.getLabel().toLowerCase(Locale.ROOT))) {
				continue;
			}
			effective.add(new EffectiveVariable(
					question.getLabel(),
					question.getFieldType(),
					question.isRequired(),
					question.getChoices(),
					question.getReferenceTable()
			));
		}
		return effective;
	}

	private List<AnsweredVariable> collectAnswers(
			CustomerInstance instance,
			List<EffectiveVariable> questions,
			Map<String, String> submitted,
			PolicyView policies
	) {
		Set<String> known = new HashSet<>();
		for (EffectiveVariable question : questions) {
			known.add(question.label().toLowerCase(Locale.ROOT));
		}
		for (String label : submitted.keySet()) {
			if (!known.contains(label.toLowerCase(Locale.ROOT))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown question " + label);
			}
		}
		List<AnsweredVariable> answered = new ArrayList<>();
		for (EffectiveVariable question : questions) {
			if (itemUiPolicyService.isHidden(policies, question.label())) {
				continue;
			}
			String value = "";
			for (Map.Entry<String, String> entry : submitted.entrySet()) {
				if (entry.getKey().equalsIgnoreCase(question.label())) {
					value = entry.getValue() == null ? "" : entry.getValue().trim();
				}
			}
			boolean required = question.required() || itemUiPolicyService.isRequired(policies, question.label());
			if (value.isEmpty()) {
				if (required) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, question.label() + " is required");
				}
				continue;
			}
			checkAnswer(instance, question, value);
			answered.add(new AnsweredVariable(question.label(), question.type().name(), value, displayValue(instance, question, value)));
		}
		return answered;
	}

	List<String> effectiveVariableLabels(UUID itemId) {
		return effectiveVariables(itemId).stream().map(EffectiveVariable::label).toList();
	}

	void requireAdminAccess(PlatformPrincipal principal) {
		requireAdmin(principal);
	}

	private String flattenAnswers(List<AnsweredVariable> answered) {
		StringBuilder description = new StringBuilder();
		for (AnsweredVariable answer : answered) {
			if (!description.isEmpty()) {
				description.append('\n');
			}
			description.append(answer.label()).append(": ").append(answer.display());
		}
		return description.toString();
	}

	private void storeAnswers(UUID instanceId, UUID requestId, UUID itemId, List<AnsweredVariable> answered) {
		Instant now = Instant.now();
		for (AnsweredVariable answer : answered) {
			CatalogRequestAnswer row = new CatalogRequestAnswer();
			row.setId(UUID.randomUUID());
			row.setInstanceId(instanceId);
			row.setRequestRecordId(requestId);
			row.setItemId(itemId);
			row.setQuestionLabel(answer.label());
			row.setFieldType(answer.type());
			row.setValue(answer.value());
			row.setCreatedAt(now);
			answerRepository.save(row);
		}
	}

	private void checkAnswer(CustomerInstance instance, EffectiveVariable question, String value) {
		switch (question.type()) {
			case NUMBER -> {
				if (!value.matches("-?\\d+(\\.\\d+)?")) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, question.label() + " must be a number");
				}
			}
			case DATE -> {
				try {
					LocalDate.parse(value);
				} catch (DateTimeParseException exception) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, question.label() + " must be a date");
				}
			}
			case BOOLEAN -> {
				if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, question.label() + " must be true or false");
				}
			}
			case CHOICE -> {
				if (jsonValues.readList(question.choices()).stream().noneMatch(choice -> choice.equals(value))) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, question.label() + " must be one of the choices");
				}
			}
			case REFERENCE -> {
				if (!referenceExists(instance, question.referenceTable(), value)) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, question.label() + " must refer to a record");
				}
			}
			default -> {
			}
		}
	}

	private boolean referenceExists(CustomerInstance instance, String referenceTable, String value) {
		UUID recordId;
		try {
			recordId = UUID.fromString(value);
		} catch (IllegalArgumentException exception) {
			return false;
		}
		if (referenceTable == null || referenceTable.isBlank() || "Person".equalsIgnoreCase(referenceTable)) {
			return userRepository.existsByIdAndInstanceIdAndActiveTrue(recordId, instance.getId());
		}
		DataTable table = findTableByLabel(instance, referenceTable);
		return table != null && physicalTableStore.exists(table.getStorageName(), recordId, instance.getId());
	}

	private String displayValue(CustomerInstance instance, EffectiveVariable question, String value) {
		if (question.type() != FieldType.REFERENCE) {
			return value;
		}
		if (question.referenceTable() == null || question.referenceTable().isBlank() || "Person".equalsIgnoreCase(question.referenceTable())) {
			return userRepository.findById(UUID.fromString(value))
					.map(user -> user.getDisplayName() == null || user.getDisplayName().isBlank() ? value : user.getDisplayName())
					.orElse(value);
		}
		return value;
	}

	private void validateVariableSpecs(List<CatalogVariableRequest.VariableSpec> specs) {
		Set<String> labels = new HashSet<>();
		for (CatalogVariableRequest.VariableSpec spec : specs) {
			String label = spec.label().trim();
			if (!labels.add(label.toLowerCase(Locale.ROOT))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The variable " + label + " is already on this item");
			}
			if (spec.type() == FieldType.JOURNAL || spec.type() == FieldType.DATE_TIME) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A catalog variable is text, number, date, choice, true/false, or a reference");
			}
			if (spec.type() == FieldType.CHOICE) {
				List<String> choices = spec.choices() == null
						? List.of()
						: spec.choices().stream().map(String::trim).filter(choice -> !choice.isBlank()).toList();
				if (choices.isEmpty()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A choice variable needs at least one option");
				}
			}
			if (spec.type() == FieldType.REFERENCE) {
				if (spec.referenceTable() == null || spec.referenceTable().isBlank()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reference variable needs a target table");
				}
			} else if (spec.referenceTable() != null && !spec.referenceTable().isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only reference variables set a target table");
			}
		}
	}

	private CatalogItem requireItem(PlatformPrincipal principal, UUID itemId) {
		CatalogItem item = itemRepository.findById(itemId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog item not found"));
		if (!item.getCatalog().getInstance().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog item not found");
		}
		return item;
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!"ADMIN".equals(principal.getRole()) && (principal.getRoles() == null || !principal.getRoles().contains("ADMIN"))) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access is required");
		}
	}

	private List<CatalogListResponse.QuestionResponse> toQuestionResponses(List<EffectiveVariable> variables) {
		return variables.stream()
				.map(question -> new CatalogListResponse.QuestionResponse(
						question.label(),
						question.type().name(),
						question.required(),
						jsonValues.readList(question.choices()),
						question.referenceTable()
				))
				.toList();
	}

	private Map<String, String> producerValues(
			PlatformPrincipal principal,
			CatalogItem item,
			DataTable target,
			List<CatalogProducerMapping> mappings,
			List<AnsweredVariable> answered,
			String description,
			String comment
	) {
		Set<String> allowed = fieldNames(target);
		Map<String, String> values = new LinkedHashMap<>();
		for (CatalogProducerMapping mapping : mappings) {
			if (!allowed.contains(mapping.getTargetField())) {
				continue;
			}
			String value = switch (mapping.getSourceKind().toUpperCase(Locale.ROOT)) {
				case "VARIABLE" -> answerValue(answered, mapping.getSourceValue());
				case "CONSTANT" -> mapping.getSourceValue() == null ? "" : mapping.getSourceValue();
				case "OPENED_FOR" -> principal.getUserId().toString();
				case "ITEM_NAME" -> item.getName();
				case "COMMENT" -> comment == null ? "" : comment.trim();
				case "ANSWERS" -> description;
				default -> "";
			};
			if (value != null && !value.isBlank()) {
				values.put(mapping.getTargetField(), value);
			}
		}
		return values;
	}

	private String answerValue(List<AnsweredVariable> answered, String label) {
		if (label == null) {
			return "";
		}
		for (AnsweredVariable answer : answered) {
			if (answer.label().equalsIgnoreCase(label)) {
				return answer.value();
			}
		}
		return "";
	}

	private List<EffectiveVariable> sharedSetVariables(UUID setId) {
		List<EffectiveVariable> variables = new ArrayList<>();
		for (CatalogVariableSetQuestion question : variableSetQuestionRepository.findByVariableSetIdOrderByPositionAsc(setId)) {
			variables.add(new EffectiveVariable(
					question.getLabel(),
					question.getFieldType(),
					question.isRequired(),
					question.getChoices(),
					question.getReferenceTable()
			));
		}
		return variables;
	}

	private Map<String, String> filterAnswers(List<EffectiveVariable> questions, Map<String, String> submitted) {
		Map<String, String> filtered = new LinkedHashMap<>();
		for (EffectiveVariable question : questions) {
			for (Map.Entry<String, String> entry : submitted.entrySet()) {
				if (entry.getKey().equalsIgnoreCase(question.label()) && entry.getValue() != null && !entry.getValue().isBlank()) {
					filtered.put(question.label(), entry.getValue().trim());
				}
			}
		}
		return filtered;
	}

	private CatalogOrderGuideResponse toOrderGuideResponse(CatalogOrderGuide guide) {
		String sharedSetName = null;
		List<CatalogListResponse.QuestionResponse> sharedVariables = List.of();
		if (guide.getSharedSetId() != null) {
			CatalogVariableSet set = variableSetRepository.findById(guide.getSharedSetId()).orElse(null);
			if (set != null) {
				sharedSetName = set.getName();
				sharedVariables = toQuestionResponses(sharedSetVariables(set.getId()));
			}
		}
		List<CatalogOrderGuideResponse.ItemRef> items = new ArrayList<>();
		for (CatalogOrderGuideItem link : orderGuideItemRepository.findByGuideIdOrderByPositionAsc(guide.getId())) {
			CatalogItem item = itemRepository.findById(link.getItemId()).orElse(null);
			if (item == null) {
				continue;
			}
			items.add(new CatalogOrderGuideResponse.ItemRef(
					item.getId(),
					item.getName(),
					item.getCatalog().getName()
			));
		}
		return new CatalogOrderGuideResponse(
				guide.getId(),
				guide.getName(),
				guide.getDetail(),
				guide.getSharedSetId(),
				sharedSetName,
				sharedVariables,
				items
		);
	}

	private CatalogProducerResponse toProducerResponse(UUID itemId, CatalogRecordProducer producer) {
		List<CatalogProducerResponse.Mapping> mappings = producerMappingRepository.findByItemIdOrderByPositionAsc(itemId).stream()
				.map(row -> new CatalogProducerResponse.Mapping(row.getSourceKind(), row.getSourceValue(), row.getTargetField()))
				.toList();
		return new CatalogProducerResponse(itemId, producer.getTargetTable(), mappings);
	}

	private CatalogVariableSetResponse toVariableSetResponse(CatalogVariableSet set) {
		List<CatalogListResponse.QuestionResponse> variables = variableSetQuestionRepository
				.findByVariableSetIdOrderByPositionAsc(set.getId()).stream()
				.map(question -> new CatalogListResponse.QuestionResponse(
						question.getLabel(),
						question.getFieldType().name(),
						question.isRequired(),
						jsonValues.readList(question.getChoices()),
						question.getReferenceTable()
				))
				.toList();
		return new CatalogVariableSetResponse(set.getId(), set.getName(), variables);
	}

	private CatalogListResponse toResponse(
			ServiceCatalog catalog,
			PlatformPrincipal principal,
			Set<UUID> groupIds,
			boolean includeUnavailable
	) {
		Map<UUID, CatalogCategory> categories = categoriesById(catalog.getId());
		List<CatalogListResponse.ItemResponse> items = new ArrayList<>();
		for (CatalogItem item : itemRepository.findByCatalogIdOrderByNameAsc(catalog.getId())) {
			if (!includeUnavailable && !isAvailable(item.getId(), principal, groupIds)) {
				continue;
			}
			CatalogCategory category = item.getCategoryId() == null ? null : categories.get(item.getCategoryId());
			List<String> tasks = fulfillmentRepository.findByItemIdOrderByPositionAsc(item.getId()).stream()
					.map(CatalogFulfillment::getShortDescription)
					.toList();
			items.add(new CatalogListResponse.ItemResponse(
					item.getId(),
					item.getName(),
					item.getDetail(),
					item.getTopic(),
					item.getCategoryId(),
					category == null ? null : category.getName(),
					toQuestionResponses(effectiveVariables(item.getId())),
					tasks
			));
		}
		return new CatalogListResponse(
				catalog.getId(),
				catalog.getName(),
				catalog.getApplicationCode(),
				categoryResponses(catalog.getId()),
				items
		);
	}

	private boolean isAvailable(UUID itemId, PlatformPrincipal principal, Set<UUID> groupIds) {
		List<CatalogItemAvailability> rules = availabilityRepository.findByItemIdOrderByCreatedAtAsc(itemId);
		if (rules.isEmpty()) {
			return true;
		}
		if (principal.getRoles() != null && principal.getRoles().contains("ADMIN")) {
			return true;
		}
		for (CatalogItemAvailability rule : rules) {
			if ("ROLE".equals(rule.getSubjectKind())
					&& rule.getRoleName() != null
					&& principal.getRoles() != null
					&& principal.getRoles().contains(rule.getRoleName())) {
				return true;
			}
			if ("GROUP".equals(rule.getSubjectKind())
					&& rule.getGroupId() != null
					&& groupIds.contains(rule.getGroupId())) {
				return true;
			}
		}
		return false;
	}

	private CatalogAdminResponse.ItemAdmin toItemAdmin(CatalogItem item, Map<UUID, CatalogCategory> categories) {
		CatalogCategory category = item.getCategoryId() == null ? null : categories.get(item.getCategoryId());
		List<CatalogAdminResponse.AvailabilityRule> rules = availabilityRepository.findByItemIdOrderByCreatedAtAsc(item.getId()).stream()
				.map(rule -> {
					String groupName = null;
					if (rule.getGroupId() != null) {
						groupName = groupRepository.findById(rule.getGroupId()).map(PlatformGroup::getName).orElse(null);
					}
					return new CatalogAdminResponse.AvailabilityRule(
							rule.getSubjectKind(),
							rule.getRoleName(),
							rule.getGroupId(),
							groupName
					);
				})
				.toList();
		return new CatalogAdminResponse.ItemAdmin(
				item.getId(),
				item.getName(),
				item.getDetail(),
				item.getTopic(),
				item.getCategoryId(),
				category == null ? null : category.getName(),
				rules
		);
	}

	private List<CatalogListResponse.CategoryResponse> categoryResponses(UUID catalogId) {
		return categoryRepository.findByCatalogIdOrderByPositionAscNameAsc(catalogId).stream()
				.map(category -> new CatalogListResponse.CategoryResponse(
						category.getId(),
						category.getName(),
						category.getDetail(),
						category.getPosition()
				))
				.toList();
	}

	private Map<UUID, CatalogCategory> categoriesById(UUID catalogId) {
		Map<UUID, CatalogCategory> map = new LinkedHashMap<>();
		for (CatalogCategory category : categoryRepository.findByCatalogIdOrderByPositionAscNameAsc(catalogId)) {
			map.put(category.getId(), category);
		}
		return map;
	}

	private ServiceCatalog requireCatalog(PlatformPrincipal principal, UUID catalogId) {
		ServiceCatalog catalog = catalogRepository.findById(catalogId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog not found"));
		if (!catalog.getInstance().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog not found");
		}
		return catalog;
	}

	private record EffectiveVariable(
			String label,
			FieldType type,
			boolean required,
			String choices,
			String referenceTable
	) {
	}

	private record AnsweredVariable(String label, String type, String value, String display) {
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
		String openedFor = values.getOrDefault("opened_for", "");
		if (openedFor.isBlank()) {
			return;
		}
		DataTable profile = findHrTable(instance, "Employee profile");
		if (profile != null) {
			for (RecordResponse row : recordService.list(principal, profile.getId())) {
				if (!openedFor.equals(row.values().getOrDefault("opened_for", ""))) {
					continue;
				}
				copyProfileValue(values, row, "department");
				copyProfileValue(values, row, "job");
				copyProfileValue(values, row, "location");
				copyProfileValue(values, row, "manager");
				break;
			}
		}
		if (values.getOrDefault("manager", "").isBlank()) {
			try {
				userRepository.findById(UUID.fromString(openedFor)).ifPresent(person -> {
					if (person.getManager() != null) {
						values.putIfAbsent("manager", person.getManager().getId().toString());
					}
				});
			} catch (IllegalArgumentException ignored) {
				// opened_for was not a person id
			}
		}
	}

	private void copyProfileValue(Map<String, String> values, RecordResponse row, String field) {
		String current = values.getOrDefault(field, "");
		if (!current.isBlank()) {
			return;
		}
		String next = row.values().getOrDefault(field, "");
		if (!next.isBlank()) {
			values.put(field, next);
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
		DataTable table = findTableByLabel(instance, label);
		if (table == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown table " + label);
		}
		return table;
	}

	private DataTable findTableByLabel(CustomerInstance instance, String label) {
		for (DataTable table : tableRepository.findForInstance(instance.getId())) {
			if (label.equalsIgnoreCase(table.getLabel())) {
				return table;
			}
		}
		return null;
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
