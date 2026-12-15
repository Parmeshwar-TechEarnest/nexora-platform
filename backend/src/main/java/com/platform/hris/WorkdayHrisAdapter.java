package com.platform.hris;

import com.platform.records.RecordResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpRequest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Workday adapter shell: client-credentials auth fields + workers sample shape.
 * Does not perform real Workday OAuth or RaaS calls yet.
 */
@Component
public class WorkdayHrisAdapter implements HrisAdapter {

	@Override
	public String code() {
		return "Workday";
	}

	@Override
	public List<String> authFields() {
		return List.of("client_id", "client_secret", "tenant");
	}

	@Override
	public Map<String, Object> samplePayload() {
		Map<String, Object> root = new LinkedHashMap<>();
		root.put("workers", List.of(HrisAdapterSupport.sampleWorker(
				"workerId",
				"WD-SAMPLE-1",
				"emailAddress",
				"legalName",
				"jobTitle",
				"organization",
				"location",
				"hireDate"
		)));
		return root;
	}

	@Override
	public void requireAuth(RecordResponse connector) {
		HrisAdapterSupport.requireAuth(connector, code());
	}

	@Override
	public HttpRequest.Builder authorize(HttpRequest.Builder builder, RecordResponse connector) {
		requireAuth(connector);
		return HrisAdapterSupport.authorizeShell(builder, connector)
				.header("X-Workday-Tenant", HrisAdapterSupport.text(connector.values().get("tenant")));
	}

	@Override
	public List<HrisInboundRequest> samplePeople(UUID connectorId) {
		return HrisAdapterSupport.oneSample(connectorId, "WD", "Workday");
	}

	@Override
	public List<HrisInboundRequest> parsePeople(String body) {
		JsonNode root = HrisAdapterSupport.readTree(body);
		JsonNode workers = root == null ? null : root.get("workers");
		if (workers == null || !workers.isArray()) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Expected a Workday workers array");
		}
		List<HrisInboundRequest> people = new ArrayList<>();
		for (JsonNode worker : workers) {
			String externalId = HrisAdapterSupport.first(worker, "workerId", "id");
			if (externalId.isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Each Workday worker needs a workerId");
			}
			Map<String, String> values = new HashMap<>();
			values.put("email", HrisAdapterSupport.first(worker, "emailAddress", "email"));
			values.put("full_name", HrisAdapterSupport.first(worker, "legalName", "displayName", "name"));
			values.put("job", HrisAdapterSupport.first(worker, "jobTitle", "job"));
			values.put("department", HrisAdapterSupport.first(worker, "organization", "department"));
			values.put("location", HrisAdapterSupport.first(worker, "location"));
			values.put("start_date", HrisAdapterSupport.first(worker, "hireDate", "start_date"));
			people.add(HrisAdapterSupport.person(externalId, values));
		}
		return people;
	}

}
