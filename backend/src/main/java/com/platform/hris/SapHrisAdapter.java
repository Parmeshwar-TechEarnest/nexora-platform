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
 * SAP SuccessFactors-adjacent Employee Central shell (SAP provider label).
 * Auth fields + Employees sample shape; no real SAP OAuth yet.
 */
@Component
public class SapHrisAdapter implements HrisAdapter {

	@Override
	public String code() {
		return "SAP";
	}

	@Override
	public List<String> authFields() {
		return List.of("client_id", "client_secret", "tenant");
	}

	@Override
	public Map<String, Object> samplePayload() {
		Map<String, Object> root = new LinkedHashMap<>();
		root.put("Employees", List.of(HrisAdapterSupport.sampleWorker(
				"PersonIdExternal",
				"SAP-SAMPLE-1",
				"Email",
				"FormattedName",
				"JobTitle",
				"Department",
				"Location",
				"StartDate"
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
				.header("X-SAP-Tenant", HrisAdapterSupport.text(connector.values().get("tenant")));
	}

	@Override
	public List<HrisInboundRequest> samplePeople(UUID connectorId) {
		return HrisAdapterSupport.oneSample(connectorId, "SAP", "SAP");
	}

	@Override
	public List<HrisInboundRequest> parsePeople(String body) {
		JsonNode root = HrisAdapterSupport.readTree(body);
		JsonNode employees = root == null ? null : root.get("Employees");
		if (employees == null || !employees.isArray()) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Expected an SAP Employees array");
		}
		List<HrisInboundRequest> people = new ArrayList<>();
		for (JsonNode employee : employees) {
			String externalId = HrisAdapterSupport.first(employee, "PersonIdExternal", "personIdExternal", "id");
			if (externalId.isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Each SAP employee needs a PersonIdExternal");
			}
			Map<String, String> values = new HashMap<>();
			values.put("email", HrisAdapterSupport.first(employee, "Email", "email"));
			values.put("full_name", HrisAdapterSupport.first(employee, "FormattedName", "displayName", "name"));
			values.put("job", HrisAdapterSupport.first(employee, "JobTitle", "job"));
			values.put("department", HrisAdapterSupport.first(employee, "Department", "department"));
			values.put("location", HrisAdapterSupport.first(employee, "Location", "location"));
			values.put("start_date", HrisAdapterSupport.first(employee, "StartDate", "start_date"));
			people.add(HrisAdapterSupport.person(externalId, values));
		}
		return people;
	}

}
