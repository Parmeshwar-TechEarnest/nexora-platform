package com.platform.records;

import com.platform.auth.PlatformPrincipal;
import com.platform.catalog.CatalogService;
import com.platform.catalog.Names;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import com.platform.domain.ReferenceTarget;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DocumentService {

	private final CatalogService catalogService;
	private final RecordService recordService;
	private final DataTableRepository tableRepository;
	private final PlatformUserRepository userRepository;

	public DocumentService(
			CatalogService catalogService,
			RecordService recordService,
			DataTableRepository tableRepository,
			PlatformUserRepository userRepository
	) {
		this.catalogService = catalogService;
		this.recordService = recordService;
		this.tableRepository = tableRepository;
		this.userRepository = userRepository;
	}

	@Transactional
	public RecordResponse generate(PlatformPrincipal principal, UUID tableId, UUID recordId, UUID templateId) {
		DataTable source = catalogService.requireReadable(principal, tableId);
		RecordResponse record = recordService.get(principal, tableId, recordId);
		if (!principal.getRoles().contains("ADMIN") && !principal.getRoles().contains("HR_AGENT") && !"ADMIN".equals(principal.getRole())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot generate a letter");
		}
		UUID applicationId = source.getApplication().getId();
		DataTable templates = requireTable(principal.getInstanceId(), applicationId, "Document template");
		DataTable documents = requireTable(principal.getInstanceId(), applicationId, "Generated document");
		RecordResponse template = recordService.get(principal, templates.getId(), templateId);
		DataTable profile = findTable(principal.getInstanceId(), applicationId, "Employee profile");
		List<FieldDefinition> profileFields = profile == null ? List.of() : catalogService.fieldsOf(profile);
		Map<String, String> profileValues = profileValues(principal, profile, record.values().getOrDefault("opened_for", ""));
		List<FieldDefinition> caseFields = catalogService.fieldsOf(source);
		String subject = fill(template.values().get("subject"), profileFields, profileValues, caseFields, record.values(), principal.getInstanceId());
		String body = fill(template.values().get("body"), profileFields, profileValues, caseFields, record.values(), principal.getInstanceId());
		Map<String, String> values = new LinkedHashMap<>();
		values.put("template", templateId.toString());
		values.put("subject", subject);
		values.put("body", body);
		values.put("hr_case", recordId.toString());
		values.put("short_description", subject);
		values.put("parent", recordId.toString());
		String openedFor = record.values().getOrDefault("opened_for", "");
		if (!openedFor.isBlank()) {
			values.put("opened_for", openedFor);
		}
		List<FieldDefinition> documentFields = catalogService.fieldsOf(documents);
		if (hasField(documentFields, "issue_status")) {
			values.put("issue_status", "Draft");
		}
		if (hasField(documentFields, "approver")) {
			String approver = profileValues.getOrDefault("manager", "");
			if (approver.isBlank() || !isUuid(approver)) {
				approver = principal.getUserId().toString();
			}
			values.put("approver", approver);
		}
		return recordService.create(principal, documents.getId(), new SaveRecordRequest(values));
	}

	private static boolean hasField(List<FieldDefinition> fields, String name) {
		for (FieldDefinition field : fields) {
			if (name.equals(field.getName())) {
				return true;
			}
		}
		return false;
	}

	@Transactional(readOnly = true)
	public String printHtml(PlatformPrincipal principal, UUID tableId, UUID recordId) {
		DataTable table = catalogService.requireReadable(principal, tableId);
		if (!"Generated document".equals(table.getLabel())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only generated letters can be printed");
		}
		RecordResponse letter = recordService.get(principal, tableId, recordId);
		String subject = letter.values().getOrDefault("subject", letter.values().getOrDefault("short_description", "Letter"));
		String body = letter.values().getOrDefault("body", "");
		String number = letter.values().getOrDefault("number", "");
		String status = letter.values().getOrDefault("issue_status", "");
		return """
				<!DOCTYPE html>
				<html lang="en">
				<head>
				<meta charset="utf-8"/>
				<title>%s</title>
				<style>
				body { font-family: Georgia, "Times New Roman", serif; margin: 2.5rem auto; max-width: 40rem; color: #111; line-height: 1.5; }
				header { margin-bottom: 1.5rem; border-bottom: 1px solid #ccc; padding-bottom: 0.75rem; }
				h1 { font-size: 1.4rem; margin: 0 0 0.35rem; }
				.meta { color: #555; font-size: 0.9rem; }
				.letter { white-space: pre-wrap; }
				@media print { body { margin: 1rem; } }
				</style>
				</head>
				<body>
				<header>
				<h1>%s</h1>
				<div class="meta">%s%s</div>
				</header>
				<div class="letter">%s</div>
				<script>window.addEventListener("load", function () { window.print(); });</script>
				</body>
				</html>
				""".formatted(
				escape(subject),
				escape(subject),
				number.isBlank() ? "" : escape(number),
				status.isBlank() ? "" : " · " + escape(status),
				escape(body)
		);
	}

	private static boolean isUuid(String value) {
		try {
			UUID.fromString(value);
			return true;
		} catch (IllegalArgumentException exception) {
			return false;
		}
	}

	private static String escape(String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		return raw
				.replace("&", "&amp;")
				.replace("<", "&lt;")
				.replace(">", "&gt;")
				.replace("\"", "&quot;");
	}

	private Map<String, String> profileValues(PlatformPrincipal principal, DataTable profile, String openedFor) {
		if (profile == null || openedFor.isBlank()) {
			return Map.of();
		}
		for (RecordResponse row : recordService.list(principal, profile.getId())) {
			if (openedFor.equals(row.values().get("opened_for"))) {
				return row.values();
			}
		}
		return Map.of();
	}

	private String fill(
			String template,
			List<FieldDefinition> firstFields,
			Map<String, String> firstValues,
			List<FieldDefinition> secondFields,
			Map<String, String> secondValues,
			UUID instanceId
	) {
		Map<String, String> tokens = new LinkedHashMap<>();
		collect(tokens, firstFields, firstValues, instanceId);
		collect(tokens, secondFields, secondValues, instanceId);
		String text = template == null ? "" : template;
		List<String> labels = new ArrayList<>(tokens.keySet());
		labels.sort((left, right) -> Integer.compare(right.length(), left.length()));
		for (String label : labels) {
			text = text.replace("{" + label + "}", tokens.get(label));
		}
		return text;
	}

	private void collect(Map<String, String> tokens, List<FieldDefinition> fields, Map<String, String> values, UUID instanceId) {
		for (FieldDefinition field : fields) {
			if (field.getFieldType() == FieldType.JOURNAL) {
				continue;
			}
			tokens.put(field.getLabel(), shown(instanceId, field, values.getOrDefault(field.getName(), "")));
		}
	}

	private String shown(UUID instanceId, FieldDefinition field, String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		if (field.getReferenceTarget() != ReferenceTarget.PERSON) {
			return raw;
		}
		try {
			return userRepository.findById(UUID.fromString(raw))
					.filter(user -> user.getInstance().getId().equals(instanceId))
					.map(PlatformUser::getDisplayName)
					.orElse(raw);
		} catch (IllegalArgumentException exception) {
			return raw;
		}
	}

	private DataTable requireTable(UUID instanceId, UUID applicationId, String label) {
		DataTable table = findTable(instanceId, applicationId, label);
		if (table == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This application has no document templates");
		}
		return table;
	}

	private DataTable findTable(UUID instanceId, UUID applicationId, String label) {
		String name = Names.code(label);
		for (DataTable table : tableRepository.findForInstance(instanceId)) {
			if (table.getApplication().getId().equals(applicationId) && name.equals(table.getName())) {
				return table;
			}
		}
		return null;
	}

}
