package com.platform.applications;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.catalog.CreateTableRequest;
import com.platform.catalog.LayoutService;
import com.platform.catalog.Names;
import com.platform.catalog.SaveAccessRuleRequest;
import com.platform.catalog.SaveFormRequest;
import com.platform.catalog.SaveListRequest;
import com.platform.catalog.SaveRelatedListsRequest;
import com.platform.catalog.RelatedListResponse;
import com.platform.domain.FieldType;
import com.platform.catalog.AccessService;
import com.platform.catalog.AddFieldsRequest;
import com.platform.domain.AccessRule;
import com.platform.domain.AccessRuleRepository;
import com.platform.domain.AccessSubject;
import com.platform.domain.ArtifactKind;
import com.platform.domain.CustomerInstance;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.PackageArtifact;
import com.platform.domain.PackageArtifactRepository;
import com.platform.behavior.BehaviorService;
import com.platform.catalog.ServiceCatalogService;
import com.platform.domain.InstalledApplication;
import com.platform.domain.InstalledApplicationRepository;
import com.platform.domain.PackageVersion;
import com.platform.domain.PackageVersionRepository;
import com.platform.domain.PlatformApplicationRepository;
import com.platform.domain.PlatformGroup;
import com.platform.domain.PlatformGroupRepository;
import com.platform.directory.RoleCatalog;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class PackageInstaller {

	private final PackageDocuments documents;
	private final CatalogService catalogService;
	private final LayoutService layoutService;
	private final AccessService accessService;
	private final RoleCatalog roleCatalog;
	private final PlatformApplicationRepository applicationRepository;
	private final DataTableRepository tableRepository;
	private final AccessRuleRepository ruleRepository;
	private final PlatformGroupRepository groupRepository;
	private final PackageArtifactRepository artifactRepository;
	private final ServiceCatalogService serviceCatalogService;
	private final BehaviorService behaviorService;
	private final InstalledApplicationRepository installedRepository;
	private final PackageVersionRepository versionRepository;

	public PackageInstaller(
			PackageDocuments documents,
			CatalogService catalogService,
			LayoutService layoutService,
			AccessService accessService,
			RoleCatalog roleCatalog,
			PlatformApplicationRepository applicationRepository,
			DataTableRepository tableRepository,
			AccessRuleRepository ruleRepository,
			PlatformGroupRepository groupRepository,
			PackageArtifactRepository artifactRepository,
			ServiceCatalogService serviceCatalogService,
			BehaviorService behaviorService,
			InstalledApplicationRepository installedRepository,
			PackageVersionRepository versionRepository
	) {
		this.documents = documents;
		this.catalogService = catalogService;
		this.layoutService = layoutService;
		this.accessService = accessService;
		this.roleCatalog = roleCatalog;
		this.applicationRepository = applicationRepository;
		this.tableRepository = tableRepository;
		this.ruleRepository = ruleRepository;
		this.groupRepository = groupRepository;
		this.artifactRepository = artifactRepository;
		this.serviceCatalogService = serviceCatalogService;
		this.behaviorService = behaviorService;
		this.installedRepository = installedRepository;
		this.versionRepository = versionRepository;
	}

	@Transactional
	public void apply(PlatformPrincipal principal, CustomerInstance instance, PackageVersion version) {
		PackageDocument document = documents.read(version.getDefinition());
		for (PackageDocument.RoleSpec role : document.roles()) {
			roleCatalog.define(instance, role.code(), role.name());
		}
		for (PackageDocument.TableSpec spec : document.tables()) {
			applyTable(principal, instance, version, spec);
		}
		for (PackageDocument.TableSpec spec : document.tables()) {
			applyRelated(principal, instance, version, spec);
		}
		store(instance, version.getCode(), ArtifactKind.CATALOG_ITEM, catalogItems(document));
		store(instance, version.getCode(), ArtifactKind.FLOW, names(document.flows()));
		store(instance, version.getCode(), ArtifactKind.NOTIFICATION, names(document.notifications()));
		store(instance, version.getCode(), ArtifactKind.SLA, names(document.slas()));
		serviceCatalogService.install(principal, instance, version.getCode(), document.catalogs());
		behaviorService.install(instance, version.getCode(), document);
		bindExternalReferences(principal, instance, version);
	}

	public List<String> roleCodes(PackageVersion version) {
		return documents.read(version.getDefinition()).roles().stream().map(PackageDocument.RoleSpec::code).toList();
	}

	private List<PackageDocument.ItemSpec> catalogItems(PackageDocument document) {
		List<PackageDocument.ItemSpec> items = new ArrayList<>(document.catalogItems() == null ? List.of() : document.catalogItems());
		if (document.catalogs() == null) {
			return items;
		}
		for (PackageDocument.CatalogSpec catalog : document.catalogs()) {
			for (PackageDocument.CatalogItemSpec item : catalog.items()) {
				items.add(new PackageDocument.ItemSpec(item.name(), item.detail()));
			}
		}
		return items;
	}

	private void applyTable(PlatformPrincipal principal, CustomerInstance instance, PackageVersion version, PackageDocument.TableSpec spec) {
		Set<String> packageTables = packageTables(version);
		DataTable existing = findTable(instance, version.getName(), spec.label());
		UUID tableId;
		if (existing == null) {
			List<CreateTableRequest.FieldRequest> fields = new ArrayList<>();
			for (PackageDocument.FieldSpec field : spec.fields()) {
				CreateTableRequest.FieldRequest request = fieldRequest(instance, version, field, packageTables);
				if (request != null) {
					fields.add(request);
				}
			}
			tableId = catalogService.createTable(principal, new CreateTableRequest(
					version.getName(),
					spec.label(),
					spec.groupName(),
					spec.extendsTask() ? catalogService.ensureTask(instance) : null,
					spec.numberPrefix(),
					fields
			)).id();
			Map<String, String> names = namesByLabel(tableId);
			layoutService.saveForm(principal, tableId, new SaveFormRequest(sections(spec, names)));
			layoutService.saveList(principal, tableId, list(spec, names));
		} else {
			tableId = existing.getId();
			List<CreateTableRequest.FieldRequest> missing = missingFields(instance, version, tableId, spec, packageTables);
			if (!missing.isEmpty()) {
				catalogService.addFields(principal, tableId, new AddFieldsRequest(missing));
			}
			Map<String, String> names = namesByLabel(tableId);
			layoutService.saveForm(principal, tableId, new SaveFormRequest(sections(spec, names)));
			layoutService.saveList(principal, tableId, list(spec, names));
		}
		addRules(principal, instance, tableId, spec);
	}

	private void applyRelated(PlatformPrincipal principal, CustomerInstance instance, PackageVersion version, PackageDocument.TableSpec spec) {
		if (spec.related() == null || spec.related().isEmpty()) {
			return;
		}
		DataTable parent = findTable(instance, version.getName(), spec.label());
		List<SaveRelatedListsRequest.RelatedRequest> lists = new ArrayList<>();
		Set<String> present = new HashSet<>();
		for (RelatedListResponse current : layoutService.relatedLists(principal, parent.getId())) {
			lists.add(new SaveRelatedListsRequest.RelatedRequest(current.label(), current.relatedTableId(), current.referenceField()));
			present.add(current.label().toLowerCase(Locale.ROOT));
		}
		for (PackageDocument.RelatedSpec item : spec.related()) {
			if (present.contains(item.label().toLowerCase(Locale.ROOT))) {
				continue;
			}
			DataTable related = findTable(instance, version.getName(), item.relatedTable());
			lists.add(new SaveRelatedListsRequest.RelatedRequest(item.label(), related.getId(), Names.code(item.referenceField())));
		}
		layoutService.saveRelatedLists(principal, parent.getId(), new SaveRelatedListsRequest(lists));
	}

	private CreateTableRequest.FieldRequest fieldRequest(CustomerInstance instance, PackageVersion version, PackageDocument.FieldSpec field, Set<String> packageTables) {
		if (field.type() == FieldType.REFERENCE && "Person".equalsIgnoreCase(field.referenceTable())) {
			return new CreateTableRequest.FieldRequest(
					field.label(),
					field.type(),
					field.required(),
					field.choices(),
					null,
					field.journalKind(),
					com.platform.domain.ReferenceTarget.PERSON
			);
		}
		UUID referenceTableId = null;
		if (field.type() == FieldType.REFERENCE) {
			DataTable target = findTable(instance, version.getName(), field.referenceTable());
			if (target == null) {
				target = findInstalledTable(instance, field.referenceTable());
			}
			if (target == null) {
				if (packageTables.contains(Names.code(field.referenceTable()))) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reference field points at a table listed earlier in this package");
				}
				return null;
			}
			referenceTableId = target.getId();
		}
		return new CreateTableRequest.FieldRequest(
				field.label(),
				field.type(),
				field.required(),
				field.choices(),
				referenceTableId,
				field.journalKind(),
				null
		);
	}

	private List<CreateTableRequest.FieldRequest> missingFields(CustomerInstance instance, PackageVersion version, UUID tableId, PackageDocument.TableSpec spec, Set<String> packageTables) {
		Set<String> present = new HashSet<>();
		for (FieldDefinition field : catalogService.fieldsOf(tableRepository.findDetailed(tableId).orElseThrow())) {
			present.add(field.getName());
		}
		List<CreateTableRequest.FieldRequest> missing = new ArrayList<>();
		for (PackageDocument.FieldSpec field : spec.fields()) {
			if (!present.contains(Names.code(field.label()))) {
				CreateTableRequest.FieldRequest request = fieldRequest(instance, version, field, packageTables);
				if (request != null) {
					missing.add(request);
				}
			}
		}
		return missing;
	}

	private void bindExternalReferences(PlatformPrincipal principal, CustomerInstance instance, PackageVersion applying) {
		for (InstalledApplication installed : installedRepository.findByInstanceId(instance.getId())) {
			PackageVersion version = installed.getCode().equals(applying.getCode())
					? applying
					: versionRepository.findByCodeAndVersionNumber(installed.getCode(), installed.getVersionNumber()).orElse(null);
			if (version == null || version.getVersionNumber() < 1) {
				continue;
			}
			PackageDocument document = documents.read(version.getDefinition());
			Set<String> packageTables = new HashSet<>();
			for (PackageDocument.TableSpec spec : document.tables()) {
				packageTables.add(Names.code(spec.label()));
			}
			for (PackageDocument.TableSpec spec : document.tables()) {
				DataTable table = findTable(instance, version.getName(), spec.label());
				if (table == null) {
					continue;
				}
				List<CreateTableRequest.FieldRequest> missing = missingFields(instance, version, table.getId(), spec, packageTables);
				if (!missing.isEmpty()) {
					catalogService.addFields(principal, table.getId(), new AddFieldsRequest(missing));
				}
				Map<String, String> names = namesByLabel(table.getId());
				layoutService.saveForm(principal, table.getId(), new SaveFormRequest(sections(spec, names)));
				layoutService.saveList(principal, table.getId(), list(spec, names));
			}
		}
	}

	private Set<String> packageTables(PackageVersion version) {
		Set<String> packageTables = new HashSet<>();
		for (PackageDocument.TableSpec spec : documents.read(version.getDefinition()).tables()) {
			packageTables.add(Names.code(spec.label()));
		}
		return packageTables;
	}

	private List<SaveFormRequest.SectionRequest> sections(PackageDocument.TableSpec spec, Map<String, String> names) {
		List<SaveFormRequest.SectionRequest> sections = new ArrayList<>();
		for (PackageDocument.SectionSpec section : spec.form()) {
			List<String> fields = section.fields().stream()
					.map(label -> names.get(label.toLowerCase(Locale.ROOT)))
					.filter(name -> name != null)
					.toList();
			if (!fields.isEmpty()) {
				sections.add(new SaveFormRequest.SectionRequest(section.name(), fields));
			}
		}
		return sections;
	}

	private SaveListRequest list(PackageDocument.TableSpec spec, Map<String, String> names) {
		List<String> columns = spec.list().columns().stream()
				.map(label -> names.get(label.toLowerCase(Locale.ROOT)))
				.filter(name -> name != null)
				.toList();
		return new SaveListRequest(
				columns,
				names.get(spec.list().sortField().toLowerCase(Locale.ROOT)),
				spec.list().sortDirection(),
				null,
				null
		);
	}

	private void addRules(PlatformPrincipal principal, CustomerInstance instance, UUID tableId, PackageDocument.TableSpec spec) {
		DataTable table = tableRepository.findDetailed(tableId).orElseThrow();
		Set<String> fieldNames = new HashSet<>();
		for (FieldDefinition field : catalogService.fieldsOf(table)) {
			fieldNames.add(field.getName());
		}
		Map<String, String> names = new LinkedHashMap<>();
		for (FieldDefinition field : catalogService.fieldsOf(table)) {
			names.put(field.getLabel().toLowerCase(Locale.ROOT), field.getName());
		}
		List<AccessRule> current = ruleRepository.findForTable(tableId);
		for (PackageDocument.RuleSpec rule : spec.access()) {
			String fieldName = rule.fieldLabel() == null ? null : names.get(rule.fieldLabel().toLowerCase(Locale.ROOT));
			UUID groupId = rule.subjectKind() == AccessSubject.GROUP ? group(instance, rule.groupName()).getId() : null;
			if (alreadyPresent(current, rule, fieldName, groupId)) {
				continue;
			}
			accessService.add(table, new SaveAccessRuleRequest(
					rule.operation(),
					rule.decision(),
					rule.subjectKind(),
					rule.roleName(),
					groupId,
					fieldName,
					rule.rowCondition(),
					null
			), fieldNames);
		}
	}

	private boolean alreadyPresent(List<AccessRule> current, PackageDocument.RuleSpec rule, String fieldName, UUID groupId) {
		for (AccessRule existing : current) {
			boolean sameGroup = groupId == null ? existing.getGroup() == null : existing.getGroup() != null && groupId.equals(existing.getGroup().getId());
			if (existing.getOperation() == rule.operation()
					&& existing.getDecision() == rule.decision()
					&& existing.getSubjectKind() == rule.subjectKind()
					&& sameText(existing.getRoleName(), rule.roleName())
					&& sameGroup
					&& sameText(existing.getFieldName(), fieldName)
					&& existing.getRowCondition() == rule.rowCondition()) {
				return true;
			}
		}
		return false;
	}

	private List<PackageDocument.ItemSpec> names(List<?> items) {
		if (items == null) {
			return List.of();
		}
		List<PackageDocument.ItemSpec> named = new ArrayList<>();
		for (Object item : items) {
			if (item instanceof PackageDocument.FlowSpec flow) {
				named.add(new PackageDocument.ItemSpec(flow.name(), flow.detail() == null ? "" : flow.detail()));
			} else if (item instanceof PackageDocument.NotificationSpec notification) {
				named.add(new PackageDocument.ItemSpec(notification.name(), notification.detail() == null ? "" : notification.detail()));
			} else if (item instanceof PackageDocument.SlaSpec sla) {
				named.add(new PackageDocument.ItemSpec(sla.name(), sla.detail() == null ? "" : sla.detail()));
			}
		}
		return named;
	}

	private void store(CustomerInstance instance, String code, ArtifactKind kind, List<PackageDocument.ItemSpec> items) {
		for (PackageDocument.ItemSpec item : items) {
			if (artifactRepository.existsByInstanceIdAndApplicationCodeAndKindAndName(instance.getId(), code, kind, item.name())) {
				continue;
			}
			PackageArtifact artifact = new PackageArtifact();
			artifact.setId(UUID.randomUUID());
			artifact.setInstance(instance);
			artifact.setApplicationCode(code);
			artifact.setKind(kind);
			artifact.setName(item.name());
			artifact.setDetail(item.detail() == null ? "" : item.detail());
			artifact.setCreatedAt(Instant.now());
			artifactRepository.save(artifact);
		}
	}

	private DataTable findInstalledTable(CustomerInstance instance, String label) {
		String name = Names.code(label);
		for (DataTable table : tableRepository.findForInstance(instance.getId())) {
			if (name.equals(table.getName())) {
				return table;
			}
		}
		return null;
	}

	private DataTable findTable(CustomerInstance instance, String applicationName, String label) {
		return applicationRepository.findByInstanceIdAndSlug(instance.getId(), Names.code(applicationName))
				.flatMap(application -> tableRepository.findByApplicationIdAndName(application.getId(), Names.code(label)))
				.orElse(null);
	}

	private Map<String, String> namesByLabel(UUID tableId) {
		Map<String, String> names = new LinkedHashMap<>();
		for (FieldDefinition field : catalogService.fieldsOf(tableRepository.findDetailed(tableId).orElseThrow())) {
			names.put(field.getLabel().toLowerCase(Locale.ROOT), field.getName());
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

	private boolean sameText(String left, String right) {
		String one = left == null ? "" : left;
		String two = right == null ? "" : right;
		return one.equals(two);
	}

}
