package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import com.platform.domain.FormTemplate;
import com.platform.domain.FormTemplateRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class FormTemplateService {

	private static final Set<String> SKIP = Set.of("number", "opened_by", "sys_id");

	private final CatalogService catalogService;
	private final FormTemplateRepository templateRepository;
	private final JsonMapper json = JsonMapper.builder().build();

	public FormTemplateService(CatalogService catalogService, FormTemplateRepository templateRepository) {
		this.catalogService = catalogService;
		this.templateRepository = templateRepository;
	}

	@Transactional(readOnly = true)
	public List<FormTemplateResponse> list(PlatformPrincipal principal, UUID tableId) {
		catalogService.requireReadable(principal, tableId);
		return templateRepository.findByUserIdAndTable_IdOrderByNameAsc(principal.getUserId(), tableId).stream()
				.map(this::response)
				.toList();
	}

	@Transactional
	public FormTemplateResponse create(PlatformPrincipal principal, UUID tableId, SaveFormTemplateRequest request) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		String name = request == null || request.name() == null ? "" : request.name().trim();
		if (name.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required");
		}
		if (name.length() > 80) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name must be 80 characters or fewer");
		}
		if (templateRepository.existsByUserAndTableAndName(principal.getUserId(), tableId, name)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That template name is already used");
		}
		Map<String, String> values = normalize(catalogService.fieldsOf(table), request == null ? null : request.values());
		if (values.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose at least one field value for the template");
		}
		FormTemplate template = new FormTemplate();
		template.setId(UUID.randomUUID());
		template.setInstanceId(principal.getInstanceId());
		template.setUserId(principal.getUserId());
		template.setTable(table);
		template.setName(name);
		template.setFieldValues(json.writeValueAsString(values));
		template.setCreatedAt(Instant.now());
		templateRepository.save(template);
		return response(template);
	}

	@Transactional
	public void delete(PlatformPrincipal principal, UUID tableId, UUID templateId) {
		catalogService.requireReadable(principal, tableId);
		FormTemplate template = templateRepository.findByIdAndUserIdAndTable_Id(templateId, principal.getUserId(), tableId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Template not found"));
		templateRepository.delete(template);
	}

	private Map<String, String> normalize(List<FieldDefinition> fields, Map<String, String> requested) {
		Map<String, FieldDefinition> byName = new LinkedHashMap<>();
		for (FieldDefinition field : fields) {
			byName.put(field.getName(), field);
		}
		Map<String, String> values = new LinkedHashMap<>();
		if (requested == null || requested.isEmpty()) {
			return values;
		}
		for (Map.Entry<String, String> entry : requested.entrySet()) {
			String name = entry.getKey() == null ? "" : entry.getKey().trim();
			if (name.isEmpty() || SKIP.contains(name)) {
				continue;
			}
			FieldDefinition field = byName.get(name);
			if (field == null || field.getFieldType() == FieldType.JOURNAL) {
				continue;
			}
			String value = entry.getValue() == null ? "" : entry.getValue().trim();
			if (value.isEmpty()) {
				continue;
			}
			values.put(name, value);
		}
		return values;
	}

	private FormTemplateResponse response(FormTemplate template) {
		Map<String, String> values = json.readValue(template.getFieldValues(), new TypeReference<Map<String, String>>() {});
		if (values == null) {
			values = Map.of();
		}
		return new FormTemplateResponse(template.getId(), template.getName(), values);
	}

}
