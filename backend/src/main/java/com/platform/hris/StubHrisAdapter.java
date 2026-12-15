package com.platform.hris;

import com.platform.records.RecordResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpRequest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class StubHrisAdapter implements HrisAdapter {

	private final JsonMapper json = JsonMapper.builder().build();

	@Override
	public String code() {
		return "Stub";
	}

	@Override
	public List<String> authFields() {
		return List.of();
	}

	@Override
	public Map<String, Object> samplePayload() {
		Map<String, Object> person = new LinkedHashMap<>();
		person.put("externalId", "STUB-SAMPLE-1");
		Map<String, String> values = new LinkedHashMap<>();
		values.put("email", "sample.worker@example.test");
		values.put("full_name", "Sample Worker");
		values.put("job", "Analyst");
		values.put("department", "Operations");
		values.put("location", "Remote");
		values.put("start_date", "2026-01-15");
		person.put("values", values);
		return Map.of("people", List.of(person));
	}

	@Override
	public void requireAuth(RecordResponse connector) {
		// Stub needs no vendor auth.
	}

	@Override
	public HttpRequest.Builder authorize(HttpRequest.Builder builder, RecordResponse connector) {
		return builder;
	}

	@Override
	public List<HrisInboundRequest> samplePeople(UUID connectorId) {
		return HrisAdapterSupport.oneSample(connectorId, "STUB", "Stub");
	}

	@Override
	public List<HrisInboundRequest> parsePeople(String body) {
		JsonNode root = HrisAdapterSupport.readTree(body);
		JsonNode peopleNode = root;
		if (root != null && root.isObject() && root.get("people") != null) {
			peopleNode = root.get("people");
		}
		if (peopleNode == null || !peopleNode.isArray()) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Expected a people array in the connector JSON");
		}
		List<HrisInboundRequest> people = new ArrayList<>();
		for (JsonNode item : peopleNode) {
			String externalId = HrisAdapterSupport.first(item, "externalId", "external_id");
			if (externalId.isBlank()) {
				throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Each person needs an externalId");
			}
			Map<String, String> values = new HashMap<>();
			JsonNode valuesNode = item.get("values");
			if (valuesNode != null && valuesNode.isObject()) {
				@SuppressWarnings("unchecked")
				Map<String, Object> raw = json.convertValue(valuesNode, Map.class);
				if (raw != null) {
					raw.forEach((key, value) -> {
						if (key != null && value != null) {
							values.put(key, String.valueOf(value));
						}
					});
				}
			}
			people.add(HrisAdapterSupport.person(externalId, values));
		}
		return people;
	}

}
