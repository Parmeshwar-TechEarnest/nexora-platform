package com.platform.hris;

import com.platform.applications.ModuleAccess;
import com.platform.auth.PlatformPrincipal;
import com.platform.directory.EffectiveRoleService;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import com.platform.records.RecordResponse;
import com.platform.records.RecordService;
import com.platform.records.SaveRecordRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class HrisPullService {

	private final ModuleAccess moduleAccess;
	private final DataTableRepository tableRepository;
	private final RecordService recordService;
	private final HrisInboundService inboundService;
	private final HrisAdapterRegistry adapters;
	private final PlatformUserRepository userRepository;
	private final EffectiveRoleService roleService;
	private final TransactionTemplate requiresNew;
	private final HttpClient http = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(10))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();

	public HrisPullService(
			ModuleAccess moduleAccess,
			DataTableRepository tableRepository,
			RecordService recordService,
			HrisInboundService inboundService,
			HrisAdapterRegistry adapters,
			PlatformUserRepository userRepository,
			EffectiveRoleService roleService,
			PlatformTransactionManager transactionManager
	) {
		this.moduleAccess = moduleAccess;
		this.tableRepository = tableRepository;
		this.recordService = recordService;
		this.inboundService = inboundService;
		this.adapters = adapters;
		this.userRepository = userRepository;
		this.roleService = roleService;
		this.requiresNew = new TransactionTemplate(transactionManager);
		this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	@Transactional(readOnly = true)
	public List<HrisAdapterResponse> listAdapters(PlatformPrincipal principal) {
		moduleAccess.require(principal, "HRIS");
		requireStaff(principal);
		return adapters.all().stream()
				.map(adapter -> new HrisAdapterResponse(adapter.code(), adapter.authFields(), adapter.samplePayload()))
				.toList();
	}

	public HrisPullResponse pull(PlatformPrincipal principal, UUID connectorId) {
		moduleAccess.require(principal, "HRIS");
		requireAdmin(principal);
		return runPull(principal, connectorId);
	}

	public String pullForJob(UUID instanceId, UUID connectorId) {
		PlatformPrincipal principal = adminOf(instanceId);
		moduleAccess.require(principal, "HRIS");
		HrisPullResponse result = runPull(principal, connectorId);
		return "HRIS pull " + result.status().toLowerCase(Locale.ROOT)
				+ ": created " + result.created()
				+ ", updated " + result.updated()
				+ ", conflicts " + result.conflicts();
	}

	private HrisPullResponse runPull(PlatformPrincipal principal, UUID connectorId) {
		DataTable connectors = requireTable(principal.getInstanceId(), "HRIS connector");
		DataTable runs = requireTable(principal.getInstanceId(), "HRIS sync run");
		RecordResponse connector = recordService.get(principal, connectors.getId(), connectorId);
		if (!"Running".equalsIgnoreCase(text(connector.values().get("status")))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This connector is paused");
		}
		Instant started = Instant.now();
		String name = text(connector.values().get("name"));
		String shortDescription = "Pull " + (name.isBlank() ? connectorId : name);
		RecordResponse run = requiresNew.execute(tx -> recordService.createGenerated(principal, runs.getId(), Map.of(
				"connector", connectorId.toString(),
				"status", "Running",
				"started_at", started.toString(),
				"created", "0",
				"updated", "0",
				"conflicts", "0",
				"detail", "",
				"short_description", shortDescription
		)));
		if (run == null) {
			throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to create the sync run");
		}
		int created = 0;
		int updated = 0;
		int conflicts = 0;
		String detail;
		String status;
		try {
			List<HrisInboundRequest> people = loadPeople(connector);
			for (HrisInboundRequest person : people) {
				try {
					HrisInboundResponse response = requiresNew.execute(tx ->
							inboundService.inbound(principal, connectorId, person));
					if (response != null && "created".equalsIgnoreCase(response.action())) {
						created += 1;
					} else {
						updated += 1;
					}
					if (response != null) {
						conflicts += response.conflictCount();
					}
				} catch (ResponseStatusException failure) {
					if (failure.getStatusCode() == HttpStatus.CONFLICT) {
						conflicts += 1;
					} else {
						throw failure;
					}
				}
			}
			status = "Succeeded";
			detail = "Processed " + people.size() + " people";
		} catch (RuntimeException failure) {
			status = "Failed";
			detail = failure.getMessage() == null || failure.getMessage().isBlank()
					? "Pull failed"
					: trim(failure.getMessage(), 400);
		}
		Instant finished = Instant.now();
		int createdFinal = created;
		int updatedFinal = updated;
		int conflictsFinal = conflicts;
		String statusFinal = status;
		String detailFinal = detail;
		requiresNew.executeWithoutResult(tx -> recordService.update(principal, runs.getId(), run.id(), new SaveRecordRequest(Map.of(
				"connector", connectorId.toString(),
				"status", statusFinal,
				"started_at", started.toString(),
				"finished_at", finished.toString(),
				"created", Integer.toString(createdFinal),
				"updated", Integer.toString(updatedFinal),
				"conflicts", Integer.toString(conflictsFinal),
				"detail", detailFinal,
				"short_description", shortDescription
		))));
		return new HrisPullResponse(run.id(), status, created, updated, conflicts, detail);
	}

	private List<HrisInboundRequest> loadPeople(RecordResponse connector) {
		HrisAdapter adapter = adapters.require(text(connector.values().get("provider")));
		String baseUrl = text(connector.values().get("base_url"));
		if (baseUrl.isBlank()) {
			adapter.requireAuth(connector);
			return adapter.samplePeople(connector.id());
		}
		return fetchPeople(adapter, connector, baseUrl);
	}

	private List<HrisInboundRequest> fetchPeople(HrisAdapter adapter, RecordResponse connector, String baseUrl) {
		URI uri;
		try {
			uri = URI.create(baseUrl.trim());
		} catch (IllegalArgumentException failure) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Base URL is not a valid address");
		}
		if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Base URL must be http or https");
		}
		HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
				.timeout(Duration.ofSeconds(20))
				.header("Accept", "application/json")
				.GET();
		HttpRequest request = adapter.authorize(builder, connector).build();
		HttpResponse<String> response;
		try {
			response = http.send(request, HttpResponse.BodyHandlers.ofString());
		} catch (Exception failure) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to reach the connector Base URL");
		}
		if (response.statusCode() < 200 || response.statusCode() >= 300) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Connector Base URL returned HTTP " + response.statusCode());
		}
		return adapter.parsePeople(response.body());
	}

	private PlatformPrincipal adminOf(UUID instanceId) {
		PlatformUser admin = userRepository.findFirstByInstanceIdAndRole(instanceId, "ADMIN")
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "No admin user for the HRIS pull"));
		return new PlatformPrincipal(admin, roleService.codes(admin));
	}

	private DataTable requireTable(UUID instanceId, String label) {
		DataTable table = tableRepository.findForInstance(instanceId).stream()
				.filter(item -> label.equals(item.getLabel()) && "HRIS connectors".equals(item.getApplication().getName()))
				.findFirst()
				.orElse(null);
		if (table == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upgrade HRIS connectors to use sync runs");
		}
		return table;
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (principal.getRoles() == null || !principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can pull from HRIS");
		}
	}

	private void requireStaff(PlatformPrincipal principal) {
		if (principal.getRoles() == null) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only HR staff can open HRIS adapters");
		}
		if (principal.getRoles().contains("ADMIN") || principal.getRoles().contains("HR_AGENT")) {
			return;
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only HR staff can open HRIS adapters");
	}

	private static String text(String value) {
		return value == null ? "" : value.trim();
	}

	private static String trim(String value, int max) {
		return value.length() <= max ? value : value.substring(0, max);
	}

}
