package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.AccessOperation;
import com.platform.catalog.PhysicalTableStore.StoredRecord;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldDefinitionRepository;
import com.platform.domain.FieldType;
import com.platform.domain.FormField;
import com.platform.domain.FormFieldRepository;
import com.platform.domain.FormLayout;
import com.platform.domain.FormLayoutRepository;
import com.platform.domain.FormSection;
import com.platform.domain.FormSectionRepository;
import com.platform.domain.ListColumn;
import com.platform.domain.ListColumnRepository;
import com.platform.domain.ListLayout;
import com.platform.domain.ListLayoutRepository;
import com.platform.domain.RelatedList;
import com.platform.domain.RelatedListRepository;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class LayoutService {

	private final CatalogService catalogService;
	private final DataTableRepository tableRepository;
	private final FieldDefinitionRepository fieldRepository;
	private final FormLayoutRepository formRepository;
	private final FormSectionRepository sectionRepository;
	private final FormFieldRepository formFieldRepository;
	private final ListLayoutRepository listRepository;
	private final ListColumnRepository listColumnRepository;
	private final RelatedListRepository relatedRepository;
	private final PhysicalTableStore physicalTableStore;
	private final AccessService accessService;

	public LayoutService(
			CatalogService catalogService,
			DataTableRepository tableRepository,
			FieldDefinitionRepository fieldRepository,
			FormLayoutRepository formRepository,
			FormSectionRepository sectionRepository,
			FormFieldRepository formFieldRepository,
			ListLayoutRepository listRepository,
			ListColumnRepository listColumnRepository,
			RelatedListRepository relatedRepository,
			PhysicalTableStore physicalTableStore,
			AccessService accessService
	) {
		this.catalogService = catalogService;
		this.tableRepository = tableRepository;
		this.fieldRepository = fieldRepository;
		this.formRepository = formRepository;
		this.sectionRepository = sectionRepository;
		this.formFieldRepository = formFieldRepository;
		this.listRepository = listRepository;
		this.listColumnRepository = listColumnRepository;
		this.relatedRepository = relatedRepository;
		this.physicalTableStore = physicalTableStore;
		this.accessService = accessService;
	}

	@Transactional
	public FormLayoutResponse form(PlatformPrincipal principal, UUID tableId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		ensure(table, catalogService.fieldsOf(table));
		return visibleForm(principal, table, readForm(table.getId()));
	}

	@Transactional
	public FormLayoutResponse saveForm(PlatformPrincipal principal, UUID tableId, SaveFormRequest request) {
		requireAdmin(principal);
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		Map<String, UUID> fieldIds = ids(fields);
		List<SaveFormRequest.SectionRequest> sections = validateSections(request.sections(), fieldIds);
		ensure(table, fields);
		UUID formId = formRepository.findByTableId(table.getId()).orElseThrow().getId();
		formFieldRepository.deleteForForm(formId);
		sectionRepository.deleteForForm(formId);
		FormLayout form = formRepository.getReferenceById(formId);
		int sectionPosition = 1;
		for (SaveFormRequest.SectionRequest sectionRequest : sections) {
			FormSection section = new FormSection();
			section.setId(UUID.randomUUID());
			section.setForm(form);
			section.setName(sectionRequest.name().trim());
			section.setAnnotation(normalizeAnnotation(sectionRequest.annotation()));
			section.setPosition(sectionPosition++);
			sectionRepository.save(section);
			int fieldPosition = 1;
			for (String fieldName : sectionRequest.fields()) {
				FormField link = new FormField();
				link.setId(UUID.randomUUID());
				link.setSection(section);
				link.setField(fieldRepository.getReferenceById(fieldIds.get(fieldName)));
				link.setPosition(fieldPosition++);
				formFieldRepository.save(link);
			}
		}
		return visibleForm(principal, table, readForm(table.getId()));
	}

	@Transactional
	public ListLayoutResponse list(PlatformPrincipal principal, UUID tableId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		ensure(table, catalogService.fieldsOf(table));
		return visibleList(principal, table, readList(table.getId()));
	}

	@Transactional
	public ListLayoutResponse saveList(PlatformPrincipal principal, UUID tableId, SaveListRequest request) {
		requireAdmin(principal);
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		Map<String, FieldDefinition> byName = byName(fields);
		ValidatedList validated = validateList(request, byName);
		ensure(table, fields);
		ListLayout layout = listRepository.findByTableId(table.getId()).orElseThrow();
		listColumnRepository.deleteForList(layout.getId());
		layout = listRepository.findById(layout.getId()).orElseThrow();
		layout.setSortDirection(validated.direction());
		layout.setSortField(validated.sortId() == null ? null : fieldRepository.getReferenceById(validated.sortId()));
		layout.setFilterField(validated.filterId() == null ? null : fieldRepository.getReferenceById(validated.filterId()));
		layout.setFilterValue(validated.filterValue());
		listRepository.save(layout);
		int position = 1;
		for (UUID columnId : validated.columnIds()) {
			ListColumn column = new ListColumn();
			column.setId(UUID.randomUUID());
			column.setList(layout);
			column.setField(fieldRepository.getReferenceById(columnId));
			column.setPosition(position++);
			listColumnRepository.save(column);
		}
		return visibleList(principal, table, readList(table.getId()));
	}

	@Transactional
	public List<RelatedListResponse> relatedLists(PlatformPrincipal principal, UUID tableId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		return readRelated(table.getId());
	}

	@Transactional
	public List<RelatedListResponse> saveRelatedLists(PlatformPrincipal principal, UUID tableId, SaveRelatedListsRequest request) {
		requireAdmin(principal);
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<PreparedRelated> prepared = validateRelated(table, request.lists());
		relatedRepository.deleteForTable(table.getId());
		DataTable managed = tableRepository.getReferenceById(table.getId());
		int position = 1;
		for (PreparedRelated item : prepared) {
			RelatedList related = new RelatedList();
			related.setId(UUID.randomUUID());
			related.setTable(managed);
			related.setLabel(item.label());
			related.setRelatedTable(tableRepository.getReferenceById(item.relatedTableId()));
			related.setReferenceField(fieldRepository.getReferenceById(item.referenceFieldId()));
			related.setPosition(position++);
			relatedRepository.save(related);
		}
		return readRelated(table.getId());
	}

	@Transactional
	public List<RelatedRecordsResponse> relatedRecords(PlatformPrincipal principal, UUID tableId, UUID recordId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> parentFields = catalogService.fieldsOf(table);
		StoredRecord parent = physicalTableStore.require(table.getStorageName(), principal.getInstanceId(), recordId, parentFields);
		if (!accessService.canRow(principal, table, AccessOperation.READ, parent.values())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
		}
		List<RelatedRecordsResponse> responses = new ArrayList<>();
		for (RelatedList related : relatedRepository.findByTableIdOrderByPositionAsc(table.getId())) {
			if (!catalogService.canReadTable(principal, related.getRelatedTable().getId())) {
				continue;
			}
			DataTable relatedTable = related.getRelatedTable();
			List<FieldDefinition> fields = catalogService.fieldsOf(relatedTable);
			ListQuery query = new ListQuery(null, false, related.getReferenceField().getName(), recordId);
			Map<UUID, Map<String, String>> journals = physicalTableStore.latestJournals(relatedTable.getId());
			List<RelatedRecordsResponse.RowResponse> rows = physicalTableStore
					.list(relatedTable.getStorageName(), principal.getInstanceId(), fields, query)
					.stream()
					.filter(record -> accessService.canRow(principal, relatedTable, AccessOperation.READ, record.values()))
					.map(record -> new RelatedRecordsResponse.RowResponse(record.id(), visibleValues(principal, relatedTable, withJournals(record, fields, journals))))
					.toList();
			List<RelatedRecordsResponse.ColumnResponse> columns = displayColumns(relatedTable.getId(), fields).stream()
					.filter(column -> accessService.canField(principal, relatedTable, AccessOperation.READ, column.name()))
					.toList();
			responses.add(new RelatedRecordsResponse(related.getLabel(), relatedTable.getId(), columns, rows));
		}
		return responses;
	}

	@Transactional
	public void ensureStored(UUID tableId) {
		DataTable table = tableRepository.findDetailed(tableId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
		ensure(table, catalogService.fieldsOf(table));
	}

	@Transactional
	public void ensureFor(PlatformPrincipal principal, UUID tableId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		ensure(table, catalogService.fieldsOf(table));
	}

	@Transactional
	public void appendMissing(PlatformPrincipal principal, UUID tableId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		ensure(table, fields);
		appendFormFields(table.getId(), fields);
		appendListColumns(table.getId(), fields);
	}

	@Transactional
	public ListQuery queryFor(DataTable table, List<FieldDefinition> fields) {
		ensure(table, fields);
		ListLayout layout = listRepository.findByTableId(table.getId()).orElse(null);
		if (layout == null) {
			return ListQuery.newestFirst();
		}
		String sortColumn = layout.getSortField() == null || layout.getSortField().getFieldType() == FieldType.JOURNAL
				? null
				: layout.getSortField().getName();
		String filterColumn = null;
		Object filterValue = null;
		if (layout.getFilterField() != null && layout.getFilterValue() != null && !layout.getFilterValue().isBlank()) {
			filterColumn = layout.getFilterField().getName();
			filterValue = parse(layout.getFilterField(), layout.getFilterValue());
		}
		return new ListQuery(sortColumn, "ASC".equals(layout.getSortDirection()), filterColumn, filterValue);
	}

	private void ensure(DataTable table, List<FieldDefinition> fields) {
		if (formRepository.findByTableId(table.getId()).isEmpty()) {
			FormLayout form = new FormLayout();
			form.setId(UUID.randomUUID());
			form.setTable(tableRepository.getReferenceById(table.getId()));
			form.setCreatedAt(Instant.now());
			formRepository.save(form);
			FormSection section = new FormSection();
			section.setId(UUID.randomUUID());
			section.setForm(form);
			section.setName("Details");
			section.setPosition(1);
			sectionRepository.save(section);
			int position = 1;
			for (FieldDefinition field : fields) {
				FormField link = new FormField();
				link.setId(UUID.randomUUID());
				link.setSection(section);
				link.setField(fieldRepository.getReferenceById(field.getId()));
				link.setPosition(position++);
				formFieldRepository.save(link);
			}
		}
		if (listRepository.findByTableId(table.getId()).isEmpty()) {
			List<FieldDefinition> columns = listColumns(fields);
			FieldDefinition sort = columns.stream().filter(field -> field.getFieldType() != FieldType.JOURNAL).findFirst().orElse(null);
			ListLayout layout = new ListLayout();
			layout.setId(UUID.randomUUID());
			layout.setTable(tableRepository.getReferenceById(table.getId()));
			layout.setSortDirection("ASC");
			layout.setSortField(sort == null ? null : fieldRepository.getReferenceById(sort.getId()));
			listRepository.save(layout);
			int position = 1;
			for (FieldDefinition field : columns) {
				ListColumn column = new ListColumn();
				column.setId(UUID.randomUUID());
				column.setList(layout);
				column.setField(fieldRepository.getReferenceById(field.getId()));
				column.setPosition(position++);
				listColumnRepository.save(column);
			}
		}
	}

	private void appendFormFields(UUID tableId, List<FieldDefinition> fields) {
		FormLayout form = formRepository.findByTableId(tableId).orElseThrow();
		List<FormSection> sections = sectionRepository.findByFormIdOrderByPositionAsc(form.getId());
		if (sections.isEmpty()) {
			return;
		}
		Set<UUID> placed = new HashSet<>();
		for (FormSection section : sections) {
			for (FormField link : formFieldRepository.findBySectionIdOrderByPositionAsc(section.getId())) {
				placed.add(link.getField().getId());
			}
		}
		FormSection target = sections.get(sections.size() - 1);
		int position = formFieldRepository.findBySectionIdOrderByPositionAsc(target.getId()).size() + 1;
		for (FieldDefinition field : fields) {
			if (!placed.add(field.getId())) {
				continue;
			}
			FormField link = new FormField();
			link.setId(UUID.randomUUID());
			link.setSection(target);
			link.setField(fieldRepository.getReferenceById(field.getId()));
			link.setPosition(position++);
			formFieldRepository.save(link);
		}
	}

	private void appendListColumns(UUID tableId, List<FieldDefinition> fields) {
		ListLayout layout = listRepository.findByTableId(tableId).orElseThrow();
		List<ListColumn> columns = listColumnRepository.findByListIdOrderByPositionAsc(layout.getId());
		Set<UUID> placed = new HashSet<>();
		for (ListColumn column : columns) {
			placed.add(column.getField().getId());
		}
		int position = columns.size() + 1;
		for (FieldDefinition field : listColumns(fields)) {
			if (!placed.add(field.getId())) {
				continue;
			}
			ListColumn column = new ListColumn();
			column.setId(UUID.randomUUID());
			column.setList(layout);
			column.setField(fieldRepository.getReferenceById(field.getId()));
			column.setPosition(position++);
			listColumnRepository.save(column);
		}
	}

	private List<FieldDefinition> listColumns(List<FieldDefinition> fields) {
		List<FieldDefinition> columns = fields.stream().filter(field -> field.getFieldType() != FieldType.JOURNAL).toList();
		return columns.isEmpty() ? fields : columns;
	}

	private FormLayoutResponse visibleForm(PlatformPrincipal principal, DataTable table, FormLayoutResponse form) {
		List<FormLayoutResponse.SectionResponse> sections = form.sections().stream()
				.map(section -> new FormLayoutResponse.SectionResponse(
						section.name(),
						section.fields().stream()
								.filter(name -> accessService.canField(principal, table, AccessOperation.READ, name))
								.toList(),
						section.annotation()
				))
				.filter(section -> !section.fields().isEmpty())
				.toList();
		return new FormLayoutResponse(sections);
	}

	private ListLayoutResponse visibleList(PlatformPrincipal principal, DataTable table, ListLayoutResponse layout) {
		List<String> columns = layout.columns().stream()
				.filter(name -> accessService.canField(principal, table, AccessOperation.READ, name))
				.toList();
		String sort = layout.sortField() != null && accessService.canField(principal, table, AccessOperation.READ, layout.sortField())
				? layout.sortField()
				: null;
		boolean showFilter = layout.filterField() != null && accessService.canField(principal, table, AccessOperation.READ, layout.filterField());
		return new ListLayoutResponse(
				columns,
				sort,
				layout.sortDirection(),
				showFilter ? layout.filterField() : null,
				showFilter ? layout.filterValue() : null
		);
	}

	private Map<String, String> visibleValues(PlatformPrincipal principal, DataTable table, Map<String, String> values) {
		Map<String, String> visible = new LinkedHashMap<>();
		for (Map.Entry<String, String> entry : values.entrySet()) {
			if (accessService.canField(principal, table, AccessOperation.READ, entry.getKey())) {
				visible.put(entry.getKey(), entry.getValue());
			}
		}
		return visible;
	}

	private FormLayoutResponse readForm(UUID tableId) {
		FormLayout form = formRepository.findByTableId(tableId).orElseThrow();
		List<FormLayoutResponse.SectionResponse> sections = new ArrayList<>();
		for (FormSection section : sectionRepository.findByFormIdOrderByPositionAsc(form.getId())) {
			List<String> names = formFieldRepository.findBySectionIdOrderByPositionAsc(section.getId()).stream()
					.map(link -> link.getField().getName())
					.toList();
			sections.add(new FormLayoutResponse.SectionResponse(section.getName(), names, section.getAnnotation()));
		}
		return new FormLayoutResponse(sections);
	}

	private String normalizeAnnotation(String annotation) {
		if (annotation == null) {
			return null;
		}
		String text = annotation.trim();
		if (text.isEmpty()) {
			return null;
		}
		if (text.length() > 1000) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Annotation must be 1000 characters or fewer");
		}
		return text;
	}

	private ListLayoutResponse readList(UUID tableId) {
		ListLayout layout = listRepository.findByTableId(tableId).orElseThrow();
		List<String> columns = listColumnRepository.findByListIdOrderByPositionAsc(layout.getId()).stream()
				.map(column -> column.getField().getName())
				.toList();
		return new ListLayoutResponse(
				columns,
				layout.getSortField() == null ? null : layout.getSortField().getName(),
				layout.getSortDirection(),
				layout.getFilterField() == null ? null : layout.getFilterField().getName(),
				layout.getFilterValue()
		);
	}

	private List<RelatedListResponse> readRelated(UUID tableId) {
		return relatedRepository.findByTableIdOrderByPositionAsc(tableId).stream()
				.map(related -> new RelatedListResponse(
						related.getLabel(),
						related.getRelatedTable().getId(),
						related.getRelatedTable().getLabel(),
						related.getReferenceField().getName()
				))
				.toList();
	}

	private List<RelatedRecordsResponse.ColumnResponse> displayColumns(UUID relatedTableId, List<FieldDefinition> fields) {
		Map<String, FieldDefinition> names = byName(fields);
		ListLayout layout = listRepository.findByTableId(relatedTableId).orElse(null);
		List<String> selected;
		if (layout == null) {
			selected = listColumns(fields).stream().map(FieldDefinition::getName).toList();
		} else {
			selected = listColumnRepository.findByListIdOrderByPositionAsc(layout.getId()).stream()
					.map(column -> column.getField().getName())
					.toList();
		}
		return selected.stream()
				.filter(names::containsKey)
				.map(name -> new RelatedRecordsResponse.ColumnResponse(name, names.get(name).getLabel()))
				.toList();
	}

	private Map<String, String> withJournals(StoredRecord record, List<FieldDefinition> fields, Map<UUID, Map<String, String>> journals) {
		Map<String, String> values = new LinkedHashMap<>(record.values());
		Map<String, String> notes = journals.getOrDefault(record.id(), Map.of());
		for (FieldDefinition field : fields) {
			if (field.getFieldType() == FieldType.JOURNAL) {
				values.put(field.getName(), notes.getOrDefault(field.getName(), ""));
			}
		}
		return values;
	}

	private List<SaveFormRequest.SectionRequest> validateSections(List<SaveFormRequest.SectionRequest> sections, Map<String, UUID> fieldIds) {
		if (sections.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add a section");
		}
		Set<String> names = new HashSet<>();
		Set<String> used = new HashSet<>();
		for (SaveFormRequest.SectionRequest section : sections) {
			String name = section.name() == null ? "" : section.name().trim();
			if (name.isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a section name");
			}
			if (!names.add(name.toLowerCase())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A section named " + name + " already exists");
			}
			for (String fieldName : section.fields()) {
				if (!fieldIds.containsKey(fieldName)) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown field " + fieldName);
				}
				if (!used.add(fieldName)) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The field " + fieldName + " is already on the form");
				}
			}
		}
		return sections;
	}

	private ValidatedList validateList(SaveListRequest request, Map<String, FieldDefinition> byName) {
		if (!request.sortDirection().equals("ASC") && !request.sortDirection().equals("DESC")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sort is ascending or descending");
		}
		List<UUID> columnIds = new ArrayList<>();
		Set<String> used = new HashSet<>();
		boolean sortable = false;
		for (String column : request.columns()) {
			FieldDefinition field = byName.get(column);
			if (field == null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown field " + column);
			}
			if (!used.add(column)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The column " + column + " is already on the list");
			}
			if (field.getFieldType() != FieldType.JOURNAL) {
				sortable = true;
			}
			columnIds.add(field.getId());
		}
		String sortName = blank(request.sortField());
		UUID sortId = null;
		if (sortName != null) {
			FieldDefinition sort = byName.get(sortName);
			if (sort == null || sort.getFieldType() == FieldType.JOURNAL || !used.contains(sortName)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a list column to sort by");
			}
			sortId = sort.getId();
		} else if (sortable) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a list column to sort by");
		}
		String filterName = blank(request.filterField());
		String filterValue = blank(request.filterValue());
		UUID filterId = null;
		if (filterName == null && filterValue != null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a field to filter");
		}
		if (filterName != null && filterValue != null) {
			FieldDefinition filter = byName.get(filterName);
			if (filter == null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown field " + filterName);
			}
			parse(filter, filterValue);
			filterId = filter.getId();
		} else {
			filterValue = null;
		}
		return new ValidatedList(columnIds, sortId, request.sortDirection(), filterId, filterValue);
	}

	private List<PreparedRelated> validateRelated(DataTable table, List<SaveRelatedListsRequest.RelatedRequest> lists) {
		List<PreparedRelated> prepared = new ArrayList<>();
		Set<String> labels = new HashSet<>();
		for (SaveRelatedListsRequest.RelatedRequest item : lists) {
			String label = item.label() == null ? "" : item.label().trim();
			if (label.isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a related list name");
			}
			if (!labels.add(label.toLowerCase())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A related list named " + label + " already exists");
			}
			DataTable related = tableRepository.findDetailed(item.relatedTableId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a table in this instance"));
			if (!related.getApplication().getInstance().getId().equals(table.getApplication().getInstance().getId())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a table in this instance");
			}
			FieldDefinition reference = catalogService.fieldsOf(related).stream()
					.filter(field -> field.getName().equals(item.referenceField()))
					.findFirst()
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a reference field"));
			if (reference.getFieldType() != FieldType.REFERENCE || reference.getReferenceTable() == null
					|| !reference.getReferenceTable().getId().equals(table.getId())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a reference field that points at this table");
			}
			prepared.add(new PreparedRelated(label, related.getId(), reference.getId()));
		}
		return prepared;
	}

	private Object parse(FieldDefinition field, String value) {
		try {
			return switch (field.getFieldType()) {
				case TEXT -> value;
				case NUMBER -> {
					if (!value.matches("-?\\d+(\\.\\d+)?")) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must be a number");
					}
					yield new BigDecimal(value);
				}
				case DATE -> Date.valueOf(LocalDate.parse(value));
				case DATE_TIME -> Timestamp.from(dateTime(value));
				case BOOLEAN -> bool(field, value);
				case CHOICE -> {
					if (!catalogService.choiceValues(field).contains(value)) {
						throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " must be one of the choices");
					}
					yield value;
				}
				case REFERENCE -> UUID.fromString(value);
				case JOURNAL -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A journal field cannot be filtered");
			};
		} catch (DateTimeParseException | IllegalArgumentException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.getLabel() + " has an invalid filter");
		}
	}

	private Instant dateTime(String value) {
		try {
			return Instant.parse(value);
		} catch (DateTimeParseException ignored) {
			try {
				return OffsetDateTime.parse(value).toInstant();
			} catch (DateTimeParseException ignoredAgain) {
				return LocalDateTime.parse(value).toInstant(ZoneOffset.UTC);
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

	private Map<String, UUID> ids(List<FieldDefinition> fields) {
		Map<String, UUID> ids = new LinkedHashMap<>();
		for (FieldDefinition field : fields) {
			ids.put(field.getName(), field.getId());
		}
		return ids;
	}

	private Map<String, FieldDefinition> byName(List<FieldDefinition> fields) {
		Map<String, FieldDefinition> names = new LinkedHashMap<>();
		for (FieldDefinition field : fields) {
			names.put(field.getName(), field);
		}
		return names;
	}

	private String blank(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!"ADMIN".equals(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can arrange the form and the list");
		}
	}

	private record ValidatedList(List<UUID> columnIds, UUID sortId, String direction, UUID filterId, String filterValue) {
	}

	private record PreparedRelated(String label, UUID relatedTableId, UUID referenceFieldId) {
	}

}
