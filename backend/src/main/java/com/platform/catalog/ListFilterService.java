package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import com.platform.conditions.ConditionEvaluator;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import com.platform.domain.SavedListFilter;
import com.platform.domain.SavedListFilterRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ListFilterService {

	private final CatalogService catalogService;
	private final SavedListFilterRepository filterRepository;
	private final JsonMapper json = JsonMapper.builder().build();

	public ListFilterService(CatalogService catalogService, SavedListFilterRepository filterRepository) {
		this.catalogService = catalogService;
		this.filterRepository = filterRepository;
	}

	@Transactional(readOnly = true)
	public List<ListFilterResponse> list(PlatformPrincipal principal, UUID tableId) {
		catalogService.requireReadable(principal, tableId);
		return filterRepository.findVisible(principal.getUserId(), tableId).stream()
				.map(filter -> response(principal, filter))
				.toList();
	}

	@Transactional
	public ListFilterResponse create(PlatformPrincipal principal, UUID tableId, SaveListFilterRequest request) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		String name = request == null || request.name() == null ? "" : request.name().trim();
		if (name.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required");
		}
		if (name.length() > 80) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name must be 80 characters or fewer");
		}
		List<FilterCondition> conditions = request.conditions() == null ? List.of() : request.conditions();
		if (conditions.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add a filter first");
		}
		boolean shared = Boolean.TRUE.equals(request.shared());
		if (shared) {
			if (filterRepository.existsByTableIdAndSharedTrueAndNameIgnoreCase(tableId, name)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That shared filter name is already used");
			}
		} else if (filterRepository.existsByUserIdAndTableIdAndNameIgnoreCase(principal.getUserId(), tableId, name)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That filter name is already used");
		}
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		List<FilterCondition> stored = conditions.stream().map(condition -> check(fields, condition)).toList();
		SavedListFilter filter = new SavedListFilter();
		filter.setId(UUID.randomUUID());
		filter.setInstanceId(principal.getInstanceId());
		filter.setUserId(principal.getUserId());
		filter.setTable(table);
		filter.setName(name);
		filter.setShared(shared);
		filter.setConditions(json.writeValueAsString(new FilterDocument(stored)));
		filter.setCreatedAt(Instant.now());
		filterRepository.save(filter);
		return response(principal, filter);
	}

	@Transactional
	public ListFilterResponse rename(PlatformPrincipal principal, UUID tableId, UUID filterId, RenameListFilterRequest request) {
		catalogService.requireReadable(principal, tableId);
		SavedListFilter filter = manageable(principal, tableId, filterId);
		String name = request == null || request.name() == null ? "" : request.name().trim();
		if (name.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required");
		}
		if (name.length() > 80) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name must be 80 characters or fewer");
		}
		if (filter.isShared()) {
			if (filterRepository.existsByTableIdAndSharedTrueAndNameIgnoreCaseAndIdNot(tableId, name, filter.getId())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That shared filter name is already used");
			}
		} else if (filterRepository.existsByUserIdAndTableIdAndNameIgnoreCaseAndIdNot(principal.getUserId(), tableId, name, filter.getId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That filter name is already used");
		}
		filter.setName(name);
		return response(principal, filter);
	}

	@Transactional
	public void delete(PlatformPrincipal principal, UUID tableId, UUID filterId) {
		catalogService.requireReadable(principal, tableId);
		filterRepository.delete(manageable(principal, tableId, filterId));
	}

	private SavedListFilter manageable(PlatformPrincipal principal, UUID tableId, UUID filterId) {
		SavedListFilter filter = filterRepository.findById(filterId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Filter not found"));
		if (!filter.getTable().getId().equals(tableId)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Filter not found");
		}
		boolean owner = filter.getUserId().equals(principal.getUserId());
		boolean admin = principal.getRoles().contains("ADMIN") || "ADMIN".equals(principal.getRole());
		if (filter.isShared()) {
			if (!owner && !admin) {
				throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the owner or an admin can change a shared filter");
			}
			return filter;
		}
		if (!owner) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Filter not found");
		}
		return filter;
	}

	private FilterCondition check(List<FieldDefinition> fields, FilterCondition condition) {
		String fieldName = condition == null || condition.field() == null ? "" : condition.field().trim();
		FieldDefinition field = fields.stream()
				.filter(item -> item.getName().equals(fieldName) && item.getFieldType() != FieldType.JOURNAL)
				.findFirst()
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a field on this table"));
		String operator = condition.operator() == null ? "" : condition.operator().trim();
		if (!ConditionEvaluator.OPERATORS.contains(operator)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a filter");
		}
		String value = condition.value() == null ? "" : condition.value().trim();
		if (ConditionEvaluator.requiresValue(operator) && value.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a value to filter by");
		}
		boolean or = condition != null && Boolean.TRUE.equals(condition.or());
		return new FilterCondition(field.getName(), operator, value, or);
	}

	private ListFilterResponse response(PlatformPrincipal principal, SavedListFilter filter) {
		FilterDocument document = json.readValue(filter.getConditions(), FilterDocument.class);
		List<FilterCondition> conditions = document.conditions() == null ? List.of() : document.conditions();
		boolean owned = filter.getUserId().equals(principal.getUserId());
		boolean admin = principal.getRoles().contains("ADMIN") || "ADMIN".equals(principal.getRole());
		boolean canManage = owned || (filter.isShared() && admin);
		return new ListFilterResponse(filter.getId(), filter.getName(), filter.isShared(), owned, canManage, conditions);
	}

}
