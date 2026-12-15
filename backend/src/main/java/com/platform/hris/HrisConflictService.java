package com.platform.hris;

import com.platform.applications.ModuleAccess;
import com.platform.auth.PlatformPrincipal;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import com.platform.records.SaveRecordRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class HrisConflictService {

	private final ModuleAccess moduleAccess;
	private final DataTableRepository tableRepository;
	private final RecordService recordService;
	private final PlatformUserRepository userRepository;

	public HrisConflictService(
			ModuleAccess moduleAccess,
			DataTableRepository tableRepository,
			RecordService recordService,
			PlatformUserRepository userRepository
	) {
		this.moduleAccess = moduleAccess;
		this.tableRepository = tableRepository;
		this.recordService = recordService;
		this.userRepository = userRepository;
	}

	@Transactional(readOnly = true)
	public List<HrisConflictResponse> listOpen(PlatformPrincipal principal) {
		moduleAccess.require(principal, "HRIS");
		requireStaff(principal);
		DataTable conflicts = requireTable(principal.getInstanceId(), "HRIS sync conflict");
		List<HrisConflictResponse> rows = new ArrayList<>();
		for (RecordResponse row : recordService.list(principal, conflicts.getId())) {
			if (!"Open".equalsIgnoreCase(text(row.values().get("status")))) {
				continue;
			}
			rows.add(toResponse(row));
		}
		return rows;
	}

	@Transactional
	public HrisResolveResponse resolve(PlatformPrincipal principal, UUID conflictId, HrisResolveRequest request) {
		moduleAccess.require(principal, "HRIS");
		requireStaff(principal);
		String decision = normalizeDecision(request.decision());
		DataTable conflicts = requireTable(principal.getInstanceId(), "HRIS sync conflict");
		DataTable links = requireTable(principal.getInstanceId(), "HRIS person link");
		RecordResponse conflict = recordService.get(principal, conflicts.getId(), conflictId);
		if (!"Open".equalsIgnoreCase(text(conflict.values().get("status")))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only Open conflicts can be resolved");
		}

		String detail;
		if ("KEEP_LOCAL".equals(decision)) {
			detail = "Kept local value";
		} else {
			detail = takeInbound(principal, links.getId(), conflict);
		}

		Map<String, String> values = new HashMap<>();
		for (Map.Entry<String, String> entry : conflict.values().entrySet()) {
			if (entry.getValue() != null) {
				values.put(entry.getKey(), entry.getValue());
			}
		}
		values.put("status", "Resolved");
		String summary = text(conflict.values().get("short_description"));
		if (!summary.isBlank()) {
			values.put("short_description", summary + " · " + decision.replace('_', ' ').toLowerCase(Locale.ROOT));
		} else {
			values.put("short_description", decision);
		}
		recordService.update(principal, conflicts.getId(), conflict.id(), new SaveRecordRequest(values));
		return new HrisResolveResponse(conflict.id(), decision, "Resolved", detail);
	}

	private String takeInbound(PlatformPrincipal principal, UUID linkTableId, RecordResponse conflict) {
		String connectorId = text(conflict.values().get("connector"));
		String externalId = text(conflict.values().get("external_id"));
		String field = text(conflict.values().get("field"));
		String incoming = text(conflict.values().get("incoming_value"));
		if (connectorId.isBlank() || externalId.isBlank() || field.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Conflict is missing connector, external id, or field");
		}

		RecordResponse link = findLink(principal, linkTableId, connectorId, externalId);
		PlatformUser person = link == null ? null : personOf(principal, text(link.values().get("person")));

		if (person == null && "Person.email".equalsIgnoreCase(field)) {
			PlatformUser byIncoming = findByEmail(principal.getInstanceId(), incoming);
			if (byIncoming == null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No person has the inbound email to link");
			}
			recordService.createGenerated(principal, linkTableId, Map.of(
					"connector", connectorId,
					"external_id", externalId,
					"person", byIncoming.getId().toString(),
					"last_sync", Instant.now().toString()
			));
			return "Linked existing person " + byIncoming.getUsername() + " to external id";
		}

		if (person == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No person link for this conflict; cannot take inbound");
		}

		if (field.toLowerCase(Locale.ROOT).startsWith("person.")) {
			applyPersonField(principal, person, field, incoming);
			userRepository.save(person);
			touchLink(principal, linkTableId, link);
			return "Applied " + field + " on " + person.getUsername();
		}
		if (field.toLowerCase(Locale.ROOT).startsWith("profile.")) {
			applyProfileField(principal, person, field, incoming);
			touchLink(principal, linkTableId, link);
			return "Applied " + field + " on profile for " + person.getUsername();
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported conflict field: " + field);
	}

	private void applyPersonField(PlatformPrincipal principal, PlatformUser person, String field, String incoming) {
		String key = field.substring("Person.".length()).trim().toLowerCase(Locale.ROOT);
		switch (key) {
			case "email" -> {
				if (incoming.isBlank()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Inbound email is blank");
				}
				PlatformUser other = findByEmail(principal.getInstanceId(), incoming);
				if (other != null && !other.getId().equals(person.getId())) {
					throw new ResponseStatusException(HttpStatus.CONFLICT, "Inbound email belongs to another person");
				}
				person.setEmail(incoming.toLowerCase(Locale.ROOT));
			}
			case "username" -> {
				if (incoming.isBlank()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Inbound username is blank");
				}
				if (userRepository.existsByInstanceIdAndUsername(principal.getInstanceId(), incoming)
						&& userRepository.findByInstanceIdAndUsername(principal.getInstanceId(), incoming)
						.filter(found -> !found.getId().equals(person.getId()))
						.isPresent()) {
					throw new ResponseStatusException(HttpStatus.CONFLICT, "Inbound username belongs to another person");
				}
				person.setUsername(incoming);
			}
			case "display_name" -> {
				if (incoming.isBlank()) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Inbound display name is blank");
				}
				person.setDisplayName(incoming);
			}
			default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported person field: " + field);
		}
	}

	private void applyProfileField(PlatformPrincipal principal, PlatformUser person, String field, String incoming) {
		DataTable profile = findTable(principal.getInstanceId(), "Employee profile", "HR Service Delivery");
		if (profile == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Install HR Service Delivery for profile conflicts");
		}
		String key = field.substring("Profile.".length()).trim().toLowerCase(Locale.ROOT);
		String column = switch (key) {
			case "job" -> "job";
			case "department" -> "department";
			case "location" -> "location";
			case "start_date" -> "start_date";
			default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported profile field: " + field);
		};
		RecordResponse existing = null;
		for (RecordResponse row : recordService.list(principal, profile.getId())) {
			if (person.getId().toString().equals(row.values().get("opened_for"))) {
				existing = row;
				break;
			}
		}
		Map<String, String> values = new HashMap<>();
		if (existing != null) {
			for (Map.Entry<String, String> entry : existing.values().entrySet()) {
				if (entry.getValue() != null && !entry.getValue().isBlank()) {
					values.put(entry.getKey(), entry.getValue());
				}
			}
		} else {
			values.put("opened_for", person.getId().toString());
			values.put("short_description", person.getDisplayName());
			values.put("status", "Active");
			values.put("job", "Unknown");
			values.put("department", "Unknown");
			values.put("start_date", LocalDate.now().toString());
		}
		values.put(column, incoming);
		values.put("opened_for", person.getId().toString());
		if (existing == null) {
			recordService.createGenerated(principal, profile.getId(), values);
		} else {
			recordService.update(principal, profile.getId(), existing.id(), new SaveRecordRequest(values));
		}
	}

	private void touchLink(PlatformPrincipal principal, UUID linkTableId, RecordResponse link) {
		if (link == null) {
			return;
		}
		Map<String, String> values = new HashMap<>();
		for (Map.Entry<String, String> entry : link.values().entrySet()) {
			if (entry.getValue() != null) {
				values.put(entry.getKey(), entry.getValue());
			}
		}
		values.put("last_sync", Instant.now().toString());
		recordService.update(principal, linkTableId, link.id(), new SaveRecordRequest(values));
	}

	private RecordResponse findLink(PlatformPrincipal principal, UUID linkTableId, String connectorId, String externalId) {
		for (RecordResponse row : recordService.list(principal, linkTableId)) {
			if (connectorId.equals(row.values().getOrDefault("connector", ""))
					&& externalId.equals(row.values().getOrDefault("external_id", ""))) {
				return row;
			}
		}
		return null;
	}

	private PlatformUser personOf(PlatformPrincipal principal, String personId) {
		if (personId == null || personId.isBlank()) {
			return null;
		}
		try {
			return userRepository.findById(UUID.fromString(personId))
					.filter(user -> user.getInstance().getId().equals(principal.getInstanceId()))
					.orElse(null);
		} catch (IllegalArgumentException exception) {
			return null;
		}
	}

	private PlatformUser findByEmail(UUID instanceId, String email) {
		if (email == null || email.isBlank()) {
			return null;
		}
		for (PlatformUser user : userRepository.findByInstanceIdOrderByDisplayNameAsc(instanceId)) {
			if (email.equalsIgnoreCase(user.getEmail())) {
				return user;
			}
		}
		return null;
	}

	private HrisConflictResponse toResponse(RecordResponse row) {
		UUID connectorId = null;
		String rawConnector = text(row.values().get("connector"));
		if (!rawConnector.isBlank()) {
			try {
				connectorId = UUID.fromString(rawConnector);
			} catch (IllegalArgumentException ignored) {
				// leave null
			}
		}
		return new HrisConflictResponse(
				row.id(),
				connectorId,
				text(row.values().get("external_id")),
				text(row.values().get("field")),
				text(row.values().get("incoming_value")),
				text(row.values().get("current_value")),
				text(row.values().get("status")),
				text(row.values().get("short_description"))
		);
	}

	private static String normalizeDecision(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Decision is required");
		}
		String value = raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
		if ("KEEP_LOCAL".equals(value) || "KEEP".equals(value) || "LOCAL".equals(value)) {
			return "KEEP_LOCAL";
		}
		if ("TAKE_INBOUND".equals(value) || "TAKE".equals(value) || "INBOUND".equals(value)) {
			return "TAKE_INBOUND";
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Decision must be KEEP_LOCAL or TAKE_INBOUND");
	}

	private DataTable requireTable(UUID instanceId, String label) {
		DataTable table = findTable(instanceId, label, "HRIS connectors");
		if (table == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Install HRIS connectors first");
		}
		return table;
	}

	private DataTable findTable(UUID instanceId, String label, String applicationName) {
		for (DataTable table : tableRepository.findForInstance(instanceId)) {
			if (label.equals(table.getLabel())
					&& table.getApplication() != null
					&& applicationName.equals(table.getApplication().getName())) {
				return table;
			}
		}
		return null;
	}

	private void requireStaff(PlatformPrincipal principal) {
		if (principal.getRoles() != null
				&& (principal.getRoles().contains("ADMIN") || principal.getRoles().contains("HR_AGENT"))) {
			return;
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only HR staff can resolve HRIS conflicts");
	}

	private static String text(String value) {
		return value == null ? "" : value.trim();
	}

}
