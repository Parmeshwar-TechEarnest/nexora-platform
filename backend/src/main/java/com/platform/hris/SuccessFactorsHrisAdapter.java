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
 * SuccessFactors OData-style adapter shell: auth fields + d.results sample shape.
 * Does not perform real SF OAuth yet.
 */
@Component
public class SuccessFactorsHrisAdapter implements HrisAdapter {

	@Override
	public String code() {
		return "SuccessFactors";
	}

	@Override
	public List<String> authFields() {
		return List.of("client_id", "client_secret", "tenant");
	}

	@Override
	public Map<String, Object> samplePayload() {
		Map<String, Object> result = HrisAdapterSupport.sampleWorker(
				"userId",
				"SF-SAMPLE-1",
				"email",
				"displayName",
				"title",
				"department",
				"location",
				"hireDate"
		);
		Map<String, Object> data = new LinkedHashMap<>();
		data.put("results", List.of(result));
		Map<String, Object> root = new LinkedHashMap<>();
		root.put("d", data);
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
				.header("X-SF-Company", HrisAdapterSupport.text(connector.values().get("tenant")));
	}

	@Override
	public List<HrisInboundRequest> samplePeople(UUID connectorId) {
		return HrisAdapterSupport.oneSample(connectorId, "SF", "SuccessFactors");
	}

	@Override
	public List<HrisInboundRequest> parsePeople(String body) {
		JsonNode root = HrisAdapterSupport.readTree(body);
		JsonNode results = null;
		if (root != null && root.get("d") != null) {
			results = root.get("d").get("results");
		}
		if (results == null || !results.isArray()) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Expected a SuccessFactors d.results array");
		}
		List<HrisInboundRequest> people = new ArrayList<>();
		for (JsonNode item : results) {
			String externalId = HrisAdapterSupport.first(item, "userId", "personIdExternal", "id");
			if (externalId.isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Each SuccessFactors row needs a userId");
			}
			Map<String, String> values = new HashMap<>();
			values.put("email", HrisAdapterSupport.first(item, "email", "emailAddress"));
			values.put("full_name", HrisAdapterSupport.first(item, "displayName", "defaultFullName", "name"));
			values.put("job", HrisAdapterSupport.first(item, "title", "jobTitle", "job"));
			values.put("department", HrisAdapterSupport.first(item, "department", "organization"));
			values.put("location", HrisAdapterSupport.first(item, "location"));
			values.put("start_date", HrisAdapterSupport.first(item, "hireDate", "startDate", "start_date"));
			people.add(HrisAdapterSupport.person(externalId, values));
		}
		return people;
	}

}
