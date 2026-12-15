package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.ClientScript;
import com.platform.domain.ClientScriptRepository;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class ClientScriptService {

	private static final Set<String> WHEN_TYPES = Set.of("ON_LOAD", "ON_CHANGE", "ON_SUBMIT");
	private static final Pattern BLOCKED = Pattern.compile(
			"(?i)(\\beval\\s*\\(|\\bFunction\\s*\\(|\\bimport\\s*\\(|\\bfetch\\s*\\(|\\bXMLHttpRequest\\b"
					+ "|\\bdocument\\s*\\.|\\bwindow\\s*\\.|\\blocalStorage\\b|\\bsessionStorage\\b|\\bindexedDB\\b"
					+ "|\\bWorker\\b|\\bWebSocket\\b|\\bprocess\\s*\\.|\\brequire\\s*\\(|\\bDeno\\s*\\."
					+ "|\\bglobalThis\\s*\\.|\\b__proto__\\b|constructor\\s*\\.\\s*constructor)"
	);

	private final CatalogService catalogService;
	private final ClientScriptRepository scriptRepository;

	public ClientScriptService(CatalogService catalogService, ClientScriptRepository scriptRepository) {
		this.catalogService = catalogService;
		this.scriptRepository = scriptRepository;
	}

	@Transactional(readOnly = true)
	public List<ClientScriptResponse> list(PlatformPrincipal principal, UUID tableId) {
		catalogService.requireReadable(principal, tableId);
		return scriptRepository.findByTableIdOrderByCreatedAtAsc(tableId).stream()
				.map(this::response)
				.toList();
	}

	@Transactional
	public ClientScriptResponse create(PlatformPrincipal principal, UUID tableId, SaveClientScriptRequest request) {
		if (principal.getRoles() == null || !principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can change the form");
		}
		DataTable table = catalogService.requireReadable(principal, tableId);
		String name = request == null || request.name() == null ? "" : request.name().trim();
		if (name.isEmpty() || name.length() > 120) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a short name for the script");
		}
		String whenType = request == null || request.whenType() == null
				? ""
				: request.whenType().trim().toUpperCase(Locale.ROOT);
		if (!WHEN_TYPES.contains(whenType)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose on load, on change, or on submit");
		}
		String fieldName = null;
		if ("ON_CHANGE".equals(whenType)) {
			fieldName = fieldName(catalogService.fieldsOf(table), request == null ? null : request.fieldName());
		}
		String script = request == null || request.script() == null ? "" : request.script().trim();
		if (script.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the script");
		}
		if (script.length() > 20000) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Keep the script under 20,000 characters");
		}
		rejectUnsafe(script);
		boolean active = request == null || request.active() == null || Boolean.TRUE.equals(request.active());
		ClientScript row = new ClientScript();
		row.setId(UUID.randomUUID());
		row.setTable(table);
		row.setName(name);
		row.setWhenType(whenType);
		row.setFieldName(fieldName);
		row.setScript(script);
		row.setActive(active);
		row.setCreatedAt(Instant.now());
		scriptRepository.save(row);
		return response(row);
	}

	static void rejectUnsafe(String script) {
		if (BLOCKED.matcher(script).find()) {
			throw new ResponseStatusException(
					HttpStatus.BAD_REQUEST,
					"This script uses a blocked call. Use g_form only."
			);
		}
	}

	private String fieldName(List<FieldDefinition> fields, String requested) {
		String name = requested == null ? "" : requested.trim();
		for (FieldDefinition field : fields) {
			if (field.getName().equals(name) && field.getFieldType() != FieldType.JOURNAL) {
				return field.getName();
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a field on this table for on change");
	}

	private ClientScriptResponse response(ClientScript script) {
		return new ClientScriptResponse(
				script.getId(),
				script.getName(),
				script.getWhenType(),
				script.getFieldName(),
				script.getScript(),
				script.isActive()
		);
	}

}
