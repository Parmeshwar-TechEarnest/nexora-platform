package com.platform.hris;

import com.platform.applications.ModuleAccess;
import com.platform.auth.PlatformPrincipal;
import com.platform.directory.RoleCatalog;
import com.platform.domain.CustomerInstance;
import com.platform.domain.CustomerInstanceRepository;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import com.platform.domain.RoleDefinition;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import com.platform.records.SaveRecordRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class HrisInboundService {

	private final ModuleAccess moduleAccess;
	private final DataTableRepository tableRepository;
	private final RecordService recordService;
	private final PlatformUserRepository userRepository;
	private final CustomerInstanceRepository instanceRepository;
	private final RoleCatalog roleCatalog;
	private final PasswordEncoder passwordEncoder;
	private final TransactionTemplate requiresNew;

	public HrisInboundService(
			ModuleAccess moduleAccess,
			DataTableRepository tableRepository,
			RecordService recordService,
			PlatformUserRepository userRepository,
			CustomerInstanceRepository instanceRepository,
			RoleCatalog roleCatalog,
			PasswordEncoder passwordEncoder,
			PlatformTransactionManager transactionManager
	) {
		this.moduleAccess = moduleAccess;
		this.tableRepository = tableRepository;
		this.recordService = recordService;
		this.userRepository = userRepository;
		this.instanceRepository = instanceRepository;
		this.roleCatalog = roleCatalog;
		this.passwordEncoder = passwordEncoder;
		this.requiresNew = new TransactionTemplate(transactionManager);
		this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	@Transactional
	public HrisInboundResponse inbound(PlatformPrincipal principal, UUID connectorId, HrisInboundRequest request) {
		moduleAccess.require(principal, "HRIS");
		requireAdmin(principal);
		DataTable connectors = requireTable(principal.getInstanceId(), "HRIS connector");
		DataTable maps = requireTable(principal.getInstanceId(), "HRIS field map");
		DataTable links = requireTable(principal.getInstanceId(), "HRIS person link");
		DataTable conflicts = requireTable(principal.getInstanceId(), "HRIS sync conflict");
		RecordResponse connector = recordService.get(principal, connectors.getId(), connectorId);
		if (!"Running".equalsIgnoreCase(text(connector.values().get("status")))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This connector is paused");
		}
		String externalId = request.externalId().trim();
		Map<String, String> incoming = request.values() == null ? Map.of() : request.values();
		Map<String, String> mapped = mapValues(principal, maps.getId(), connectorId, incoming);
		String email = mapped.getOrDefault("Person.email", "").trim().toLowerCase(Locale.ROOT);
		String displayName = mapped.getOrDefault("Person.display_name", "").trim();
		String username = mapped.getOrDefault("Person.username", "").trim();
		if (email.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mapped Person.email is required");
		}
		if (displayName.isBlank()) {
			displayName = email;
		}
		if (username.isBlank()) {
			username = usernameFromEmail(email);
		}

		RecordResponse link = findLink(principal, links.getId(), connectorId, externalId);
		PlatformUser person;
		String action;
		int conflictCount = 0;
		if (link != null) {
			person = userRepository.findById(UUID.fromString(link.values().get("person")))
					.filter(user -> user.getInstance().getId().equals(principal.getInstanceId()))
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Linked person is missing"));
			conflictCount += applyPersonUpdate(principal, conflicts.getId(), connectorId, externalId, person, email, displayName, username);
			action = "updated";
			recordService.update(principal, links.getId(), link.id(), new SaveRecordRequest(Map.of(
					"connector", connectorId.toString(),
					"external_id", externalId,
					"person", person.getId().toString(),
					"last_sync", Instant.now().toString()
			)));
		} else {
			PlatformUser byEmail = findByEmail(principal.getInstanceId(), email);
			if (byEmail != null) {
				logConflict(principal, conflicts.getId(), connectorId, externalId, "Person.email", email, byEmail.getEmail(),
						"Email already belongs to " + byEmail.getUsername());
				throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already belongs to another person; conflict logged");
			}
			if (userRepository.existsByInstanceIdAndUsername(principal.getInstanceId(), username)) {
				username = uniqueUsername(principal.getInstanceId(), username);
			}
			person = createPerson(principal, displayName, email, username);
			recordService.createGenerated(principal, links.getId(), Map.of(
					"connector", connectorId.toString(),
					"external_id", externalId,
					"person", person.getId().toString(),
					"last_sync", Instant.now().toString()
			));
			action = "created";
		}
		conflictCount += applyProfile(principal, mapped, person);
		return new HrisInboundResponse(person.getId(), person.getUsername(), action, conflictCount);
	}

	private Map<String, String> mapValues(PlatformPrincipal principal, UUID mapTableId, UUID connectorId, Map<String, String> incoming) {
		Map<String, String> mapped = new LinkedHashMap<>();
		for (RecordResponse row : recordService.list(principal, mapTableId)) {
			if (!connectorId.toString().equals(row.values().getOrDefault("connector", ""))) {
				continue;
			}
			if (!"Yes".equalsIgnoreCase(text(row.values().get("published")))) {
				continue;
			}
			String source = text(row.values().get("source_field"));
			String target = text(row.values().get("target_field"));
			if (source.isBlank() || target.isBlank()) {
				continue;
			}
			String value = valueOf(incoming, source);
			if (value != null && !value.isBlank()) {
				mapped.put(target, value.trim());
			}
		}
		return mapped;
	}

	private static String valueOf(Map<String, String> incoming, String source) {
		for (Map.Entry<String, String> entry : incoming.entrySet()) {
			if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(source)) {
				return entry.getValue();
			}
		}
		return null;
	}

	private int applyPersonUpdate(
			PlatformPrincipal principal,
			UUID conflictTableId,
			UUID connectorId,
			String externalId,
			PlatformUser person,
			String email,
			String displayName,
			String username
	) {
		int conflicts = 0;
		if (!email.equalsIgnoreCase(person.getEmail())) {
			PlatformUser other = findByEmail(principal.getInstanceId(), email);
			if (other != null && !other.getId().equals(person.getId())) {
				logConflict(principal, conflictTableId, connectorId, externalId, "Person.email", email, person.getEmail(),
						"Inbound email is used by another person");
				conflicts++;
			} else {
				person.setEmail(email);
			}
		}
		person.setDisplayName(displayName);
		if (!username.equals(person.getUsername())) {
			if (userRepository.existsByInstanceIdAndUsername(principal.getInstanceId(), username)
					&& userRepository.findByInstanceIdAndUsername(principal.getInstanceId(), username)
					.filter(found -> !found.getId().equals(person.getId()))
					.isPresent()) {
				logConflict(principal, conflictTableId, connectorId, externalId, "Person.username", username, person.getUsername(),
						"Username already used");
				conflicts++;
			} else {
				person.setUsername(username);
			}
		}
		userRepository.save(person);
		return conflicts;
	}

	private int applyProfile(PlatformPrincipal principal, Map<String, String> mapped, PlatformUser person) {
		DataTable profile = findTable(principal.getInstanceId(), "Employee profile", "HR Service Delivery");
		if (profile == null) {
			return 0;
		}
		Map<String, String> profileValues = new HashMap<>();
		putProfile(profileValues, mapped, "job", "Profile.job");
		putProfile(profileValues, mapped, "department", "Profile.department");
		putProfile(profileValues, mapped, "location", "Profile.location");
		putProfile(profileValues, mapped, "start_date", "Profile.start_date");
		if (profileValues.isEmpty()) {
			return 0;
		}
		RecordResponse existing = null;
		for (RecordResponse row : recordService.list(principal, profile.getId())) {
			if (person.getId().toString().equals(row.values().get("opened_for"))) {
				existing = row;
				break;
			}
		}
		if (existing == null) {
			profileValues.putIfAbsent("job", "Unknown");
			profileValues.putIfAbsent("department", "Unknown");
			profileValues.putIfAbsent("start_date", LocalDate.now().toString());
			profileValues.put("opened_for", person.getId().toString());
			profileValues.put("short_description", person.getDisplayName());
			profileValues.put("status", "Active");
			recordService.createGenerated(principal, profile.getId(), profileValues);
			return 0;
		}
		Map<String, String> update = new HashMap<>();
		for (Map.Entry<String, String> entry : existing.values().entrySet()) {
			if (entry.getValue() != null && !entry.getValue().isBlank()) {
				update.put(entry.getKey(), entry.getValue());
			}
		}
		update.putAll(profileValues);
		update.put("opened_for", person.getId().toString());
		recordService.update(principal, profile.getId(), existing.id(), new SaveRecordRequest(update));
		return 0;
	}

	private static void putProfile(Map<String, String> profileValues, Map<String, String> mapped, String field, String target) {
		String value = mapped.get(target);
		if (value != null && !value.isBlank()) {
			profileValues.put(field, value.trim());
		}
	}

	private PlatformUser createPerson(PlatformPrincipal principal, String displayName, String email, String username) {
		CustomerInstance instance = instanceRepository.findById(principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance not found"));
		Integer limit = instance.getPeopleLimit();
		if (limit != null && userRepository.countByInstanceId(instance.getId()) >= limit) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This company can have " + limit + " people");
		}
		roleCatalog.ensure(instance);
		RoleDefinition employee = roleCatalog.require(principal.getInstanceId(), "EMPLOYEE");
		PlatformUser person = new PlatformUser();
		person.setId(UUID.randomUUID());
		person.setInstance(instance);
		person.setUsername(username);
		person.setDisplayName(displayName);
		person.setEmail(email);
		person.setActive(true);
		person.setRole("EMPLOYEE");
		person.setPasswordHash(passwordEncoder.encode(UUID.randomUUID() + "-hris-sync"));
		person.setCreatedAt(Instant.now());
		person.getRoles().add(employee);
		return userRepository.save(person);
	}

	private void logConflict(
			PlatformPrincipal principal,
			UUID conflictTableId,
			UUID connectorId,
			String externalId,
			String field,
			String incoming,
			String current,
			String summary
	) {
		requiresNew.executeWithoutResult(status -> recordService.createGenerated(principal, conflictTableId, Map.of(
				"connector", connectorId.toString(),
				"external_id", externalId,
				"field", field,
				"incoming_value", incoming == null ? "" : incoming,
				"current_value", current == null ? "" : current,
				"status", "Open",
				"short_description", summary
		)));
	}

	private RecordResponse findLink(PlatformPrincipal principal, UUID linkTableId, UUID connectorId, String externalId) {
		for (RecordResponse row : recordService.list(principal, linkTableId)) {
			if (connectorId.toString().equals(row.values().getOrDefault("connector", ""))
					&& externalId.equals(row.values().getOrDefault("external_id", ""))) {
				return row;
			}
		}
		return null;
	}

	private PlatformUser findByEmail(UUID instanceId, String email) {
		for (PlatformUser user : userRepository.findByInstanceIdOrderByDisplayNameAsc(instanceId)) {
			if (email.equalsIgnoreCase(user.getEmail())) {
				return user;
			}
		}
		return null;
	}

	private String uniqueUsername(UUID instanceId, String base) {
		String candidate = base;
		int index = 2;
		while (userRepository.existsByInstanceIdAndUsername(instanceId, candidate)) {
			candidate = base + index;
			index++;
		}
		return candidate;
	}

	private static String usernameFromEmail(String email) {
		int at = email.indexOf('@');
		String local = at > 0 ? email.substring(0, at) : email;
		String cleaned = local.replaceAll("[^a-zA-Z0-9._-]", "").toLowerCase(Locale.ROOT);
		return cleaned.isBlank() ? "hris.user" : cleaned;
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

	private static void requireAdmin(PlatformPrincipal principal) {
		if (!"ADMIN".equals(principal.getRole()) && !principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin API key can sync HRIS people");
		}
	}

	private static String text(String value) {
		return value == null ? "" : value.trim();
	}

}
