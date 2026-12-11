package com.platform.integration;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.OutboundCall;
import com.platform.domain.OutboundCallRepository;
import com.platform.domain.OutboundEndpoint;
import com.platform.domain.OutboundEndpointRepository;
import com.platform.properties.PropertyService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class OutboundService {

	private static final int ENDPOINT_LIMIT = 20;
	private static final String PRIMARY_NAME = "Primary";

	private final PropertyService properties;
	private final OutboundEndpointRepository endpoints;
	private final OutboundCallRepository calls;
	private final OutboundCallRecorder recorder;
	private final JsonMapper json = JsonMapper.builder().build();
	private final HttpClient http = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(3))
			.followRedirects(HttpClient.Redirect.NEVER)
			.build();

	public OutboundService(
			PropertyService properties,
			OutboundEndpointRepository endpoints,
			OutboundCallRepository calls,
			OutboundCallRecorder recorder
	) {
		this.properties = properties;
		this.endpoints = endpoints;
		this.calls = calls;
		this.recorder = recorder;
	}

	public OutboundAddressResponse address(PlatformPrincipal principal) {
		requireAdmin(principal);
		return new OutboundAddressResponse(current(principal.getInstanceId()));
	}

	public OutboundAddressResponse save(PlatformPrincipal principal, String address) {
		requireAdmin(principal);
		String value = address == null ? "" : address.trim();
		if (!value.isBlank()) {
			requireHttp(value);
		}
		properties.apply(
				principal.getInstanceId(),
				PropertyService.INTEGRATION_ADDRESS,
				value,
				"Address that receives a call after a record is saved"
		);
		return new OutboundAddressResponse(value);
	}

	@Transactional(readOnly = true)
	public List<OutboundEndpointResponse> listEndpoints(PlatformPrincipal principal) {
		requireAdmin(principal);
		return endpoints.findByInstanceIdOrderByNameAsc(principal.getInstanceId()).stream()
				.map(this::toEndpoint)
				.toList();
	}

	@Transactional
	public OutboundEndpointResponse createEndpoint(PlatformPrincipal principal, OutboundEndpointRequest request) {
		requireAdmin(principal);
		UUID instanceId = principal.getInstanceId();
		String name = request == null || request.name() == null ? "" : request.name().trim();
		String address = request == null || request.address() == null ? "" : request.address().trim();
		if (name.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required");
		}
		if (name.length() > 80) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name must be 80 characters or fewer");
		}
		if (PRIMARY_NAME.equalsIgnoreCase(name)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Primary is reserved for the integration.address property");
		}
		if (address.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Address is required");
		}
		requireHttp(address);
		if (address.length() > 200) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Address must be 200 characters or fewer");
		}
		if (endpoints.countByInstanceId(instanceId) >= ENDPOINT_LIMIT) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This company already has " + ENDPOINT_LIMIT + " outbound addresses");
		}
		if (endpoints.existsByInstanceIdAndNameIgnoreCase(instanceId, name)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That endpoint name is already used");
		}
		OutboundEndpoint endpoint = new OutboundEndpoint();
		endpoint.setId(UUID.randomUUID());
		endpoint.setInstanceId(instanceId);
		endpoint.setName(name);
		endpoint.setAddress(address);
		endpoint.setCreatedAt(Instant.now());
		return toEndpoint(endpoints.save(endpoint));
	}

	@Transactional
	public void deleteEndpoint(PlatformPrincipal principal, UUID endpointId) {
		requireAdmin(principal);
		OutboundEndpoint endpoint = endpoints.findByIdAndInstanceId(endpointId, principal.getInstanceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Endpoint not found"));
		endpoints.delete(endpoint);
	}

	@Transactional(readOnly = true)
	public List<OutboundCallResponse> listCalls(PlatformPrincipal principal) {
		requireAdmin(principal);
		return calls.findByInstanceIdOrderByCalledAtDesc(principal.getInstanceId()).stream()
				.limit(50)
				.map(this::toCall)
				.toList();
	}

	public void afterSave(UUID instanceId, String table, String number, List<OutboundChange> changes) {
		if (changes.isEmpty()) {
			return;
		}
		List<OutboundChange> copy = List.copyOf(changes);
		String safeNumber = number == null ? "" : number;
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			send(instanceId, table, safeNumber, copy);
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				send(instanceId, table, safeNumber, copy);
			}
		});
	}

	private void send(UUID instanceId, String table, String number, List<OutboundChange> changes) {
		List<Target> targets = targets(instanceId);
		if (targets.isEmpty()) {
			return;
		}
		String body;
		try {
			body = json.writeValueAsString(new OutboundMessage(number, table, changes));
		} catch (Exception ex) {
			return;
		}
		String tableLabel = table == null ? "" : table;
		for (Target target : targets) {
			deliver(instanceId, target, tableLabel, number, body);
		}
	}

	private List<Target> targets(UUID instanceId) {
		List<Target> targets = new ArrayList<>();
		String primary = current(instanceId);
		if (!primary.isBlank()) {
			targets.add(new Target(null, PRIMARY_NAME, primary));
		}
		for (OutboundEndpoint endpoint : endpoints.findByInstanceIdOrderByNameAsc(instanceId)) {
			targets.add(new Target(endpoint.getId(), endpoint.getName(), endpoint.getAddress()));
		}
		return targets;
	}

	private void deliver(UUID instanceId, Target target, String table, String number, String body) {
		boolean succeeded = false;
		Integer statusCode = null;
		String detail = null;
		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(target.address()))
					.timeout(Duration.ofSeconds(3))
					.header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString(body))
					.build();
			HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
			statusCode = response.statusCode();
			succeeded = statusCode >= 200 && statusCode < 300;
			if (!succeeded) {
				detail = "HTTP " + statusCode;
			}
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			detail = "Interrupted";
		} catch (Exception ex) {
			detail = trimDetail(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
		}
		try {
			recorder.remember(
					instanceId,
					target.endpointId(),
					target.name(),
					target.address(),
					table,
					number,
					succeeded,
					statusCode,
					detail
			);
		} catch (RuntimeException ex) {
			// The record is already saved.
		}
	}

	private String current(UUID instanceId) {
		return properties.value(instanceId, PropertyService.INTEGRATION_ADDRESS, "").trim();
	}

	private OutboundEndpointResponse toEndpoint(OutboundEndpoint endpoint) {
		return new OutboundEndpointResponse(endpoint.getId(), endpoint.getName(), endpoint.getAddress());
	}

	private OutboundCallResponse toCall(OutboundCall call) {
		return new OutboundCallResponse(
				call.getId(),
				call.getEndpointId(),
				call.getEndpointName(),
				call.getAddress(),
				call.getTableLabel(),
				call.getRecordNumber(),
				call.isSucceeded(),
				call.getStatusCode(),
				call.getDetail(),
				call.getCalledAt()
		);
	}

	private void requireAdmin(PlatformPrincipal principal) {
		if (!principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can set the outbound address");
		}
	}

	public static void requireHttp(String address) {
		URI uri;
		try {
			uri = URI.create(address);
		} catch (IllegalArgumentException ex) {
			throw rejected();
		}
		String scheme = uri.getScheme();
		if (uri.getHost() == null || scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
			throw rejected();
		}
	}

	private static String trimDetail(String detail) {
		String value = detail.trim();
		if (value.length() <= 200) {
			return value;
		}
		return value.substring(0, 200);
	}

	private static ResponseStatusException rejected() {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, "The address must start with http:// or https://");
	}

	private record Target(UUID endpointId, String name, String address) {
	}

}
