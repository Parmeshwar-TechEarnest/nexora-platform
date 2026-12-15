package com.platform.applications;

import com.platform.catalog.Names;
import com.platform.domain.AccessSubject;
import com.platform.domain.FieldType;
import com.platform.domain.PackageVersion;
import com.platform.domain.PackageVersionRepository;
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
public class PackagePublisher {

	private static final Map<String, String> TASK_FIELDS = taskFields();

	private final PackageVersionRepository versionRepository;
	private final PackageDocuments documents;

	public PackagePublisher(PackageVersionRepository versionRepository, PackageDocuments documents) {
		this.versionRepository = versionRepository;
		this.documents = documents;
	}

	@Transactional(readOnly = true)
	public List<PackageVersionResponse> list() {
		return versionRepository.findAll().stream()
				.sorted((left, right) -> {
					int byCode = left.getCode().compareTo(right.getCode());
					return byCode != 0 ? byCode : Integer.compare(left.getVersionNumber(), right.getVersionNumber());
				})
				.map(this::toResponse)
				.toList();
	}

	@Transactional
	public PackageVersionResponse publish(PublishPackageRequest request) {
		String code = code(request.code());
		String name = request.name().trim();
		versionRepository.findFirstByCodeOrderByVersionNumberDesc(code).ifPresent(existing -> {
			if (!existing.getName().equals(name)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Keep the application name when you publish the next version");
			}
		});
		PackageDocument document = document(request);
		Integer highest = versionRepository.highestVersion(code);
		PackageVersion version = new PackageVersion();
		version.setId(UUID.randomUUID());
		version.setCode(code);
		version.setVersionNumber(highest == null ? 1 : highest + 1);
		version.setName(name);
		version.setDescription(request.description().trim());
		version.setDefinition(documents.write(document));
		version.setReleaseTrack(ReleaseTrack.normalize(request.releaseTrack()));
		version.setPublishedAt(Instant.now());
		versionRepository.save(version);
		return toResponse(version);
	}

	private PackageDocument document(PublishPackageRequest request) {
		List<PackageDocument.RoleSpec> roles = new ArrayList<>();
		Set<String> roleCodes = new HashSet<>(RoleCatalog.STANDARD.keySet());
		for (PublishPackageRequest.RoleSpec role : emptyRoles(request.roles())) {
			String roleCode = role.code().trim().toUpperCase(Locale.ROOT);
			if (!roleCode.matches("[A-Z][A-Z0-9_]{1,39}")) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A role code starts with a letter");
			}
			if (!roleCodes.add(roleCode)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The role " + roleCode + " is already in this package");
			}
			roles.add(new PackageDocument.RoleSpec(roleCode, role.name().trim()));
		}
		List<PackageDocument.TableSpec> tables = new ArrayList<>();
		Set<String> packageTableNames = new HashSet<>();
		for (PublishPackageRequest.TableSpec table : request.tables()) {
			packageTableNames.add(Names.code(table.label()));
		}
		Set<String> tableNames = new HashSet<>();
		for (PublishPackageRequest.TableSpec table : request.tables()) {
			tables.add(table(table, roleCodes, tableNames, packageTableNames));
		}
		checkRelated(tables);
		Map<String, TableFields> index = index(tables);
		List<PackageDocument.NotificationSpec> notifications = notifications(request.notifications());
		return new PackageDocument(
				tables,
				roles,
				items(request.catalogItems(), "catalog item"),
				flows(request.flows(), index, notifications),
				notifications,
				slas(request.slas(), index),
				catalogs(request.catalogs(), index),
				businessRules(request.businessRules(), index)
		);
	}

	private PackageDocument.TableSpec table(PublishPackageRequest.TableSpec table, Set<String> roleCodes, Set<String> tableNames, Set<String> packageTableNames) {
		String label = table.label().trim();
		String tableName = Names.code(label);
		if (!tableNames.add(tableName)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Two tables resolve to the same name");
		}
		if (table.extendsTask()) {
			if (table.numberPrefix() == null || !table.numberPrefix().trim().matches("[A-Za-z]{2,6}")) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A number prefix is two to six letters");
			}
		} else if (table.numberPrefix() != null && !table.numberPrefix().isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only a table that extends Task has a number prefix");
		}
		Map<String, String> known = new LinkedHashMap<>();
		if (table.extendsTask()) {
			known.putAll(TASK_FIELDS);
		}
		List<PackageDocument.FieldSpec> fields = new ArrayList<>();
		for (PublishPackageRequest.FieldSpec field : table.fields()) {
			String fieldLabel = field.label().trim();
			String fieldName = Names.code(fieldLabel);
			if (known.containsKey(fieldName)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, fieldLabel + " is already a field");
			}
			String referenceTable = null;
			if (field.type() == FieldType.REFERENCE) {
				String target = field.referenceTable() == null ? "" : field.referenceTable().trim();
				String targetName = Names.code(target);
				if (target.equalsIgnoreCase("Person")) {
					referenceTable = "Person";
				} else if (target.isBlank() || targetName.equals(tableName)) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reference field points at a table listed earlier in this package");
				} else if (tableNames.contains(targetName) || !packageTableNames.contains(targetName)) {
					referenceTable = target;
				} else {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reference field points at a table listed earlier in this package");
				}
			} else if (field.referenceTable() != null && !field.referenceTable().isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only a reference field points at another table");
			}
			if (field.type() == FieldType.CHOICE && (field.choices() == null || field.choices().stream().allMatch(choice -> choice == null || choice.isBlank()))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A choice field needs at least one option");
			}
			if (field.type() == FieldType.JOURNAL && field.journalKind() == null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A journal field is either comments or work notes");
			}
			if (field.type() != FieldType.JOURNAL && field.journalKind() != null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only a journal field records comments or work notes");
			}
			known.put(fieldName, fieldLabel);
			List<String> choices = field.type() == FieldType.CHOICE
					? field.choices().stream().map(String::trim).filter(choice -> !choice.isBlank()).toList()
					: List.of();
			fields.add(new PackageDocument.FieldSpec(
					fieldLabel,
					field.type(),
					field.required(),
					choices,
					field.type() == FieldType.JOURNAL ? field.journalKind() : null,
					referenceTable
			));
		}
		List<PackageDocument.SectionSpec> sections = new ArrayList<>();
		Set<String> sectionNames = new HashSet<>();
		Set<String> usedOnForm = new HashSet<>();
		for (PublishPackageRequest.SectionSpec section : table.form()) {
			String sectionName = section.name().trim();
			if (!sectionNames.add(sectionName.toLowerCase(Locale.ROOT))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A section named " + sectionName + " already exists");
			}
			List<String> sectionFields = new ArrayList<>();
			for (String fieldLabel : section.fields()) {
				String fieldName = requireField(known, fieldLabel);
				if (!usedOnForm.add(fieldName)) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The field " + fieldLabel + " is already on the form");
				}
				sectionFields.add(known.get(fieldName));
			}
			sections.add(new PackageDocument.SectionSpec(sectionName, sectionFields));
		}
		Set<String> usedOnList = new HashSet<>();
		List<String> columns = new ArrayList<>();
		for (String column : table.list().columns()) {
			String fieldName = requireField(known, column);
			if (!usedOnList.add(fieldName)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The column " + column + " is already on the list");
			}
			columns.add(known.get(fieldName));
		}
		String sortName = requireField(known, table.list().sortField());
		if (!usedOnList.contains(sortName)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a list column to sort by");
		}
		String direction = table.list().sortDirection().trim().toUpperCase(Locale.ROOT);
		if (!direction.equals("ASC") && !direction.equals("DESC")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sort is ascending or descending");
		}
		List<PackageDocument.RuleSpec> rules = new ArrayList<>();
		for (PublishPackageRequest.RuleSpec rule : table.access() == null ? List.<PublishPackageRequest.RuleSpec>of() : table.access()) {
			if (rule.fieldLabel() != null && !rule.fieldLabel().isBlank() && rule.rowCondition() != null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A rule applies to a field or a row");
			}
			String roleName = null;
			String groupName = null;
			if (rule.subjectKind() == AccessSubject.ROLE) {
				roleName = rule.roleName() == null ? "" : rule.roleName().trim().toUpperCase(Locale.ROOT);
				if (!roleCodes.contains(roleName)) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a role in this package");
				}
			} else {
				groupName = rule.groupName() == null ? "" : rule.groupName().trim();
				if (groupName.isBlank()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a group");
				}
			}
			String fieldLabel = null;
			if (rule.fieldLabel() != null && !rule.fieldLabel().isBlank()) {
				fieldLabel = known.get(requireField(known, rule.fieldLabel()));
			}
			rules.add(new PackageDocument.RuleSpec(
					rule.operation(),
					rule.decision(),
					rule.subjectKind(),
					roleName,
					groupName,
					fieldLabel,
					rule.rowCondition()
			));
		}
		return new PackageDocument.TableSpec(
				label,
				table.extendsTask(),
				table.extendsTask() ? table.numberPrefix().trim().toUpperCase(Locale.ROOT) : null,
				table.groupName().trim(),
				fields,
				sections,
				new PackageDocument.ListSpec(columns, known.get(sortName), direction),
				rules,
				related(table.related())
		);
	}

	private List<PackageDocument.RelatedSpec> related(List<PublishPackageRequest.RelatedSpec> requested) {
		List<PackageDocument.RelatedSpec> related = new ArrayList<>();
		Set<String> labels = new HashSet<>();
		for (PublishPackageRequest.RelatedSpec item : requested == null ? List.<PublishPackageRequest.RelatedSpec>of() : requested) {
			String label = item.label().trim();
			if (!labels.add(label.toLowerCase(Locale.ROOT))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A related list named " + label + " already exists");
			}
			related.add(new PackageDocument.RelatedSpec(label, item.relatedTable().trim(), item.referenceField().trim()));
		}
		return related;
	}

	private void checkRelated(List<PackageDocument.TableSpec> tables) {
		Map<String, PackageDocument.TableSpec> byName = new LinkedHashMap<>();
		for (PackageDocument.TableSpec table : tables) {
			byName.put(Names.code(table.label()), table);
		}
		for (PackageDocument.TableSpec table : tables) {
			for (PackageDocument.RelatedSpec item : table.related() == null ? List.<PackageDocument.RelatedSpec>of() : table.related()) {
				PackageDocument.TableSpec related = byName.get(Names.code(item.relatedTable()));
				if (related == null) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The related table " + item.relatedTable() + " is not in this package");
				}
				boolean points = related.fields().stream().anyMatch(field ->
						field.type() == FieldType.REFERENCE
								&& Names.code(field.label()).equals(Names.code(item.referenceField()))
								&& field.referenceTable() != null
								&& Names.code(field.referenceTable()).equals(Names.code(table.label())));
				if (!points) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a reference field on " + item.relatedTable() + " that points at " + table.label());
				}
			}
		}
	}

	private String requireField(Map<String, String> known, String label) {
		String name = Names.code(label == null ? "" : label);
		if (!known.containsKey(name)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown field " + label);
		}
		return name;
	}

	private List<PackageDocument.ItemSpec> items(List<PublishPackageRequest.ItemSpec> requested, String kind) {
		List<PackageDocument.ItemSpec> items = new ArrayList<>();
		Set<String> names = new HashSet<>();
		for (PublishPackageRequest.ItemSpec item : requested == null ? List.<PublishPackageRequest.ItemSpec>of() : requested) {
			String name = item.name().trim();
			if (!names.add(name.toLowerCase(Locale.ROOT))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The " + kind + " " + name + " is already in this package");
			}
			items.add(new PackageDocument.ItemSpec(name, item.detail() == null ? "" : item.detail().trim()));
		}
		return items;
	}

	private List<PublishPackageRequest.RoleSpec> emptyRoles(List<PublishPackageRequest.RoleSpec> roles) {
		return roles == null ? List.of() : roles;
	}

	private PackageVersionResponse toResponse(PackageVersion version) {
		PackageDocument document = documents.read(version.getDefinition());
		return new PackageVersionResponse(
				version.getCode(),
				version.getVersionNumber(),
				version.getName(),
				version.getDescription(),
				version.getReleaseTrack() == null || version.getReleaseTrack().isBlank()
						? ReleaseTrack.STABLE
						: version.getReleaseTrack(),
				document.tables().size(),
				document.roles().size(),
				size(document.catalogItems()),
				size(document.flows()),
				size(document.notifications()),
				size(document.slas())
		);
	}

	private int size(List<?> values) {
		return values == null ? 0 : values.size();
	}

	private Map<String, TableFields> index(List<PackageDocument.TableSpec> tables) {
		Map<String, TableFields> index = new LinkedHashMap<>();
		for (PackageDocument.TableSpec table : tables) {
			Map<String, String> fields = new LinkedHashMap<>();
			if (table.extendsTask()) {
				fields.putAll(TASK_FIELDS);
			}
			for (PackageDocument.FieldSpec field : table.fields()) {
				fields.put(Names.code(field.label()), field.label());
			}
			index.put(table.label().toLowerCase(Locale.ROOT), new TableFields(table.label(), table.extendsTask(), fields));
		}
		return index;
	}

	private List<PackageDocument.BusinessRuleSpec> businessRules(List<PublishPackageRequest.BusinessRuleSpec> requested, Map<String, TableFields> index) {
		List<PackageDocument.BusinessRuleSpec> rules = new ArrayList<>();
		Set<String> names = new HashSet<>();
		for (PublishPackageRequest.BusinessRuleSpec rule : requested == null ? List.<PublishPackageRequest.BusinessRuleSpec>of() : requested) {
			String name = unique(names, rule.name(), "business rule");
			TableFields table = requireTable(index, rule.table());
			boolean reject = rule.rejectMessage() != null && !rule.rejectMessage().isBlank();
			boolean sets = rule.setField() != null && !rule.setField().isBlank();
			boolean unique = rule.uniqueField() != null && !rule.uniqueField().isBlank();
			if (unique) {
				if (!reject || sets) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A unique rule names the field and the message");
				}
			} else if (reject == sets) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A business rule rejects a save or sets a field");
			}
			String conditionField = null;
			String conditionValue = null;
			if (rule.conditionField() != null && !rule.conditionField().isBlank()) {
				conditionField = column(table, rule.conditionField());
				if (rule.conditionValue() == null) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A condition needs a value");
				}
				conditionValue = rule.conditionValue().trim();
			} else if (reject && !unique) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reject rule names the field and value that block the save");
			}
			rules.add(new PackageDocument.BusinessRuleSpec(
					name,
					table.label(),
					conditionField,
					conditionValue,
					sets ? column(table, rule.setField()) : null,
					sets ? (rule.setValue() == null ? "" : rule.setValue().trim()) : null,
					reject ? rule.rejectMessage().trim() : null,
					unique ? column(table, rule.uniqueField()) : null
			));
		}
		return rules;
	}

	private List<PackageDocument.FlowSpec> flows(
			List<PublishPackageRequest.FlowSpec> requested,
			Map<String, TableFields> index,
			List<PackageDocument.NotificationSpec> notifications
	) {
		List<PackageDocument.FlowSpec> flows = new ArrayList<>();
		Set<String> names = new HashSet<>();
		for (PublishPackageRequest.FlowSpec flow : requested == null ? List.<PublishPackageRequest.FlowSpec>of() : requested) {
			String name = unique(names, flow.name(), "flow");
			String detail = flow.detail() == null ? "" : flow.detail().trim();
			boolean legacy = (flow.table() == null || flow.table().isBlank()) && (flow.steps() == null || flow.steps().isEmpty());
			if (legacy) {
				flows.add(new PackageDocument.FlowSpec(name, detail, null, null, List.of(), null, null));
				continue;
			}
			TableFields table = requireTable(index, flow.table());
			String when = flow.when() == null ? "" : flow.when().trim().toUpperCase(Locale.ROOT);
			if (!when.equals("AFTER_INSERT") && !when.equals("AFTER_UPDATE")) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow runs after insert or after update");
			}
			if (flow.steps() == null || flow.steps().isEmpty()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow needs at least one step");
			}
			List<PackageDocument.StepSpec> steps = new ArrayList<>();
			for (PublishPackageRequest.StepSpec step : flow.steps()) {
				String action = step.action().trim().toUpperCase(Locale.ROOT);
				steps.add(switch (action) {
					case "APPROVAL" -> new PackageDocument.StepSpec("APPROVAL", column(table, step.approverField()), null, null, null, null, null, null, null, null, null, null, null, null);
					case "TASK" -> taskStep(index, step);
					case "NOTIFY" -> notifyStep(table, notifications, step);
					case "SET" -> setStep(index, table, step);
					default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow step asks for approval, creates a task, sends a notification, or sets a field");
				});
			}
			String conditionField = null;
			String conditionValue = null;
			if (flow.conditionField() != null && !flow.conditionField().isBlank()) {
				conditionField = column(table, flow.conditionField());
				if (flow.conditionValue() == null) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow condition needs a value");
				}
				conditionValue = flow.conditionValue().trim();
			}
			flows.add(new PackageDocument.FlowSpec(name, detail, table.label(), when, steps, conditionField, conditionValue));
		}
		return flows;
	}

	private PackageDocument.StepSpec taskStep(Map<String, TableFields> index, PublishPackageRequest.StepSpec step) {
		TableFields target = requireTable(index, step.taskTable());
		if (!target.extendsTask()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A flow task uses a table that extends Task");
		}
		if (step.shortDescription() == null || step.shortDescription().isBlank() || step.assignmentGroup() == null || step.assignmentGroup().isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A task step names the work and the assignment group");
		}
		return new PackageDocument.StepSpec("TASK", null, target.label(), step.shortDescription().trim(), step.assignmentGroup().trim(), null, null, null, null, null, null, null, null, null);
	}

	private PackageDocument.StepSpec notifyStep(
			TableFields table,
			List<PackageDocument.NotificationSpec> notifications,
			PublishPackageRequest.StepSpec step
	) {
		if (step.notification() == null || step.notification().isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A notification step names the notification");
		}
		String notification = step.notification().trim();
		boolean known = notifications.stream().anyMatch(item -> item.name().equalsIgnoreCase(notification) && item.subject() != null && !item.subject().isBlank());
		if (!known) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown notification " + notification);
		}
		return new PackageDocument.StepSpec("NOTIFY", null, null, null, null, notification, column(table, step.recipientField()), null, null, null, null, null, null, null);
	}

	private PackageDocument.StepSpec setStep(Map<String, TableFields> index, TableFields source, PublishPackageRequest.StepSpec step) {
		TableFields target = requireTable(index, step.taskTable());
		if (step.assignments() == null || step.assignments().isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A set step names at least one field");
		}
		String matchField = step.matchField() == null || step.matchField().isBlank() ? null : column(target, step.matchField());
		String matchFrom = step.matchFrom() == null || step.matchFrom().isBlank() ? null : column(source, step.matchFrom());
		String whenField = step.whenField() == null || step.whenField().isBlank() ? null : column(target, step.whenField());
		if (whenField != null && step.whenValue() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A set step condition needs a value");
		}
		List<PackageDocument.Assignment> assignments = new ArrayList<>();
		for (PublishPackageRequest.Assignment assignment : step.assignments()) {
			column(target, assignment.field());
			validateValue(index, source, assignment.value());
			assignments.add(new PackageDocument.Assignment(column(target, assignment.field()), assignment.value() == null ? "" : assignment.value().trim()));
		}
		return new PackageDocument.StepSpec(
				"SET",
				null,
				target.label(),
				null,
				null,
				null,
				null,
				matchField,
				matchFrom,
				whenField,
				whenField == null ? null : step.whenValue(),
				Boolean.TRUE.equals(step.createIfMissing()),
				step.updateExisting() == null || step.updateExisting(),
				assignments
		);
	}

	private void validateValue(Map<String, TableFields> index, TableFields source, String value) {
		if (value == null || value.isBlank()) {
			return;
		}
		for (String part : value.split("\\|")) {
			String token = part.trim();
			if (!token.startsWith("{") || !token.endsWith("}")) {
				continue;
			}
			String body = token.substring(1, token.length() - 1).trim();
			if (body.equals("Today")) {
				continue;
			}
			int dot = body.indexOf('.');
			if (dot > 0) {
				TableFields related = requireTable(index, body.substring(0, dot));
				String field = body.substring(dot + 1).trim();
				if (!field.equals("id")) {
					column(related, field);
				}
				continue;
			}
			column(source, body);
		}
	}

	private List<PackageDocument.NotificationSpec> notifications(List<PublishPackageRequest.NotificationSpec> requested) {
		List<PackageDocument.NotificationSpec> notifications = new ArrayList<>();
		Set<String> names = new HashSet<>();
		for (PublishPackageRequest.NotificationSpec notification : requested == null ? List.<PublishPackageRequest.NotificationSpec>of() : requested) {
			String name = unique(names, notification.name(), "notification");
			String detail = notification.detail() == null ? "" : notification.detail().trim();
			String subject = notification.subject() == null ? "" : notification.subject().trim();
			String body = notification.body() == null ? "" : notification.body().trim();
			if (subject.isBlank() && !body.isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A notification needs a subject");
			}
			notifications.add(new PackageDocument.NotificationSpec(name, detail, subject.isBlank() ? null : subject, subject.isBlank() ? null : body));
		}
		return notifications;
	}

	private List<PackageDocument.SlaSpec> slas(List<PublishPackageRequest.SlaSpec> requested, Map<String, TableFields> index) {
		List<PackageDocument.SlaSpec> slas = new ArrayList<>();
		Set<String> names = new HashSet<>();
		for (PublishPackageRequest.SlaSpec sla : requested == null ? List.<PublishPackageRequest.SlaSpec>of() : requested) {
			String name = unique(names, sla.name(), "SLA");
			String detail = sla.detail() == null ? "" : sla.detail().trim();
			boolean legacy = (sla.table() == null || sla.table().isBlank()) && (sla.startField() == null || sla.startField().isBlank());
			if (legacy) {
				slas.add(new PackageDocument.SlaSpec(name, detail, null, null, null, null, null, null, null));
				continue;
			}
			TableFields table = requireTable(index, sla.table());
			if (sla.startField() == null || sla.startField().isBlank() || sla.startValue() == null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An SLA starts when a field matches a value");
			}
			if (sla.durationMinutes() == null || sla.durationMinutes() < 0) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An SLA has a duration in minutes");
			}
			String schedule = sla.schedule() == null || sla.schedule().isBlank() ? "CLOCK" : sla.schedule().trim().toUpperCase(Locale.ROOT);
			if (!schedule.equals("CLOCK") && !schedule.equals("BUSINESS")) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An SLA uses a clock or business hours");
			}
			String pauseField = null;
			String pauseValue = null;
			boolean pauseNamed = sla.pauseField() != null && !sla.pauseField().isBlank();
			if (pauseNamed) {
				pauseField = column(table, sla.pauseField());
				if (sla.pauseValue() == null) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A pause condition needs a value");
				}
				pauseValue = sla.pauseValue().trim();
			}
			slas.add(new PackageDocument.SlaSpec(
					name,
					detail,
					table.label(),
					column(table, sla.startField()),
					sla.startValue().trim(),
					pauseField,
					pauseValue,
					sla.durationMinutes(),
					schedule
			));
		}
		return slas;
	}

	private TableFields requireTable(Map<String, TableFields> index, String label) {
		TableFields table = index.get(label == null ? "" : label.trim().toLowerCase(Locale.ROOT));
		if (table == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown table " + label);
		}
		return table;
	}

	private String column(TableFields table, String label) {
		String name = Names.code(label == null ? "" : label);
		String canonical = table.fields().get(name);
		if (canonical == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown field " + label);
		}
		return canonical;
	}

	private String unique(Set<String> names, String raw, String kind) {
		String name = raw.trim();
		if (!names.add(name.toLowerCase(Locale.ROOT))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The " + kind + " " + name + " is already in this package");
		}
		return name;
	}

	private record TableFields(String label, boolean extendsTask, Map<String, String> fields) {
	}

	private List<PackageDocument.CatalogSpec> catalogs(List<PublishPackageRequest.CatalogSpec> requested, Map<String, TableFields> index) {
		List<PackageDocument.CatalogSpec> catalogs = new ArrayList<>();
		Set<String> names = new HashSet<>();
		for (PublishPackageRequest.CatalogSpec catalog : requested == null ? List.<PublishPackageRequest.CatalogSpec>of() : requested) {
			String name = catalog.name().trim();
			if (!names.add(name.toLowerCase(Locale.ROOT))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The catalog " + name + " is already in this package");
			}
			List<PackageDocument.CatalogItemSpec> items = new ArrayList<>();
			Set<String> itemNames = new HashSet<>();
			for (PublishPackageRequest.CatalogItemSpec item : catalog.items()) {
				String itemName = item.name().trim();
				if (!itemNames.add(itemName.toLowerCase(Locale.ROOT))) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The catalog item " + itemName + " is already in this catalog");
				}
				String topic = item.topic() == null || item.topic().isBlank() ? null : item.topic().trim();
				items.add(new PackageDocument.CatalogItemSpec(
						itemName,
						item.detail() == null ? "" : item.detail().trim(),
						questions(item.questions()),
						fulfillment(index, item.fulfillment()),
						topic
				));
			}
			catalogs.add(new PackageDocument.CatalogSpec(name, items));
		}
		return catalogs;
	}

	private List<PackageDocument.QuestionSpec> questions(List<PublishPackageRequest.QuestionSpec> requested) {
		List<PackageDocument.QuestionSpec> questions = new ArrayList<>();
		Set<String> labels = new HashSet<>();
		for (PublishPackageRequest.QuestionSpec question : requested == null ? List.<PublishPackageRequest.QuestionSpec>of() : requested) {
			String label = question.label().trim();
			if (!labels.add(label.toLowerCase(Locale.ROOT))) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The question " + label + " is already on this item");
			}
			if (question.type() == FieldType.JOURNAL || question.type() == FieldType.DATE_TIME) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A catalog variable is text, number, date, choice, true/false, or a reference");
			}
			List<String> choices = List.of();
			if (question.type() == FieldType.CHOICE) {
				choices = question.choices() == null ? List.of() : question.choices().stream().map(String::trim).filter(choice -> !choice.isBlank()).toList();
				if (choices.isEmpty()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A choice variable needs at least one option");
				}
			}
			String referenceTable = null;
			if (question.type() == FieldType.REFERENCE) {
				referenceTable = question.referenceTable() == null ? "" : question.referenceTable().trim();
				if (referenceTable.isBlank()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reference variable needs a target table");
				}
			} else if (question.referenceTable() != null && !question.referenceTable().isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only reference variables set a target table");
			}
			questions.add(new PackageDocument.QuestionSpec(label, question.type(), question.required(), choices, referenceTable));
		}
		return questions;
	}

	private List<PackageDocument.FulfillmentSpec> fulfillment(Map<String, TableFields> index, List<PublishPackageRequest.FulfillmentSpec> requested) {
		List<PackageDocument.FulfillmentSpec> tasks = new ArrayList<>();
		for (PublishPackageRequest.FulfillmentSpec task : requested == null ? List.<PublishPackageRequest.FulfillmentSpec>of() : requested) {
			String target = task.targetTable() == null || task.targetTable().isBlank() ? null : task.targetTable().trim();
			if (target != null && !requireTable(index, target).extendsTask()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A catalog item opens a table that extends Task");
			}
			tasks.add(new PackageDocument.FulfillmentSpec(task.shortDescription().trim(), task.assignmentGroup().trim(), target));
		}
		return tasks;
	}

	private String code(String value) {
		String code = value.trim().toUpperCase(Locale.ROOT);
		if (!code.matches("[A-Z][A-Z0-9_]{1,39}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An application code starts with a letter");
		}
		return code;
	}

	private static Map<String, String> taskFields() {
		Map<String, String> fields = new LinkedHashMap<>();
		fields.put("number", "Number");
		fields.put("state", "State");
		fields.put("priority", "Priority");
		fields.put("assignment_group", "Assignment group");
		fields.put("assigned_to", "Assigned to");
		fields.put("short_description", "Short description");
		fields.put("description", "Description");
		fields.put("opened_by", "Opened by");
		fields.put("opened_for", "Opened for");
		fields.put("opened_at", "Opened at");
		fields.put("closed_at", "Closed at");
		fields.put("parent", "Parent");
		fields.put("comments", "Comments");
		fields.put("work_notes", "Work notes");
		return Map.copyOf(fields);
	}

}
