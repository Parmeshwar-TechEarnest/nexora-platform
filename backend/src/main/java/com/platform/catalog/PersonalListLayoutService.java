package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.PersonalListLayout;
import com.platform.domain.PersonalListLayoutRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class PersonalListLayoutService {

	private final CatalogService catalogService;
	private final PersonalListLayoutRepository layoutRepository;
	private final JsonMapper json = JsonMapper.builder().build();

	public PersonalListLayoutService(CatalogService catalogService, PersonalListLayoutRepository layoutRepository) {
		this.catalogService = catalogService;
		this.layoutRepository = layoutRepository;
	}

	@Transactional(readOnly = true)
	public PersonalListLayoutResponse get(PlatformPrincipal principal, UUID tableId) {
		catalogService.requireReadable(principal, tableId);
		return layoutRepository.findByUserIdAndTable_Id(principal.getUserId(), tableId)
				.map(this::response)
				.orElseGet(() -> new PersonalListLayoutResponse(false, List.of(), Map.of()));
	}

	@Transactional
	public PersonalListLayoutResponse save(PlatformPrincipal principal, UUID tableId, SavePersonalListRequest request) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<String> columns = normalizeColumns(catalogService.fieldsOf(table), request == null ? null : request.columns());
		Map<String, Integer> widths = normalizeWidths(columns, request == null ? null : request.widths());
		PersonalListLayout layout = layoutRepository.findByUserIdAndTable_Id(principal.getUserId(), tableId)
				.orElseGet(() -> {
					PersonalListLayout created = new PersonalListLayout();
					created.setId(UUID.randomUUID());
					created.setInstanceId(principal.getInstanceId());
					created.setUserId(principal.getUserId());
					created.setTable(table);
					return created;
				});
		layout.setColumns(json.writeValueAsString(columns));
		layout.setWidths(json.writeValueAsString(widths));
		layout.setUpdatedAt(Instant.now());
		layoutRepository.save(layout);
		return new PersonalListLayoutResponse(true, columns, widths);
	}

	@Transactional
	public void reset(PlatformPrincipal principal, UUID tableId) {
		catalogService.requireReadable(principal, tableId);
		layoutRepository.deleteByUserIdAndTable_Id(principal.getUserId(), tableId);
	}

	private PersonalListLayoutResponse response(PersonalListLayout layout) {
		List<String> columns = json.readValue(layout.getColumns(), new TypeReference<List<String>>() {});
		Map<String, Integer> widths = json.readValue(layout.getWidths(), new TypeReference<Map<String, Integer>>() {});
		if (columns == null) {
			columns = List.of();
		}
		if (widths == null) {
			widths = Map.of();
		}
		return new PersonalListLayoutResponse(true, columns, widths);
	}

	private List<String> normalizeColumns(List<FieldDefinition> fields, List<String> requested) {
		if (requested == null || requested.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose at least one column");
		}
		Set<String> known = new LinkedHashSet<>();
		for (FieldDefinition field : fields) {
			known.add(field.getName());
		}
		List<String> columns = new ArrayList<>();
		Set<String> seen = new LinkedHashSet<>();
		for (String raw : requested) {
			String name = raw == null ? "" : raw.trim();
			if (name.isEmpty()) {
				continue;
			}
			if (!known.contains(name)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown column: " + name);
			}
			if (seen.add(name)) {
				columns.add(name);
			}
		}
		if (columns.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose at least one column");
		}
		return columns;
	}

	private Map<String, Integer> normalizeWidths(List<String> columns, Map<String, Integer> requested) {
		Map<String, Integer> widths = new LinkedHashMap<>();
		if (requested == null || requested.isEmpty()) {
			return widths;
		}
		Set<String> allowed = new LinkedHashSet<>(columns);
		for (Map.Entry<String, Integer> entry : requested.entrySet()) {
			String name = entry.getKey() == null ? "" : entry.getKey().trim();
			if (!allowed.contains(name) || entry.getValue() == null) {
				continue;
			}
			int width = entry.getValue();
			if (width < 60 || width > 800) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Column width must be between 60 and 800");
			}
			widths.put(name, width);
		}
		return widths;
	}

}
