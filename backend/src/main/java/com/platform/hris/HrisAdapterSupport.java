package com.platform.hris;

import com.platform.records.RecordResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpRequest;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

final class HrisAdapterSupport {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private HrisAdapterSupport() {
	}

	static String text(String value) {
		return value == null ? "" : value.trim();
	}

	static String text(JsonNode node) {
		if (node == null || node.isNull()) {
			return "";
		}
		return node.asText("").trim();
	}

	static String first(JsonNode node, String... names) {
		for (String name : names) {
			String value = text(node.get(name));
			if (!value.isBlank()) {
				return value;
			}
		}
		return "";
	}

	static void requireAuth(RecordResponse connector, String provider) {
		if (text(connector.values().get("client_id")).isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Set Client id for " + provider);
		}
		if (text(connector.values().get("client_secret")).isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Set Client secret for " + provider);
		}
		if (text(connector.values().get("tenant")).isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Set Tenant for " + provider);
		}
	}

	static HttpRequest.Builder authorizeShell(HttpRequest.Builder builder, RecordResponse connector) {
		String clientId = text(connector.values().get("client_id"));
		String tenant = text(connector.values().get("tenant"));
		return builder
				.header("Authorization", "Bearer shell-" + clientId)
				.header("X-HRIS-Tenant", tenant)
				.header("X-HRIS-Auth", "client_credentials_shell");
	}

	static JsonNode readTree(String body) {
		try {
			return JSON.readTree(body == null ? "" : body);
		} catch (RuntimeException failure) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Connector Base URL did not return JSON");
		}
	}

	static HrisInboundRequest person(String externalId, Map<String, String> values) {
		return new HrisInboundRequest(externalId, values);
	}

	static List<HrisInboundRequest> oneSample(UUID connectorId, String prefix, String display) {
		String stamp = Long.toString(Instant.now().getEpochSecond());
		String shortId = connectorId.toString().substring(0, 8);
		String externalId = prefix + "-" + shortId + "-" + stamp;
		Map<String, String> values = new HashMap<>();
		values.put("email", prefix.toLowerCase(Locale.ROOT) + ".pull." + stamp + "@example.test");
		values.put("full_name", display + " Pull " + stamp);
		values.put("job", "Analyst");
		values.put("department", "Operations");
		values.put("location", "Remote");
		values.put("start_date", "2026-01-15");
		return List.of(person(externalId, values));
	}

	static Map<String, Object> sampleWorker(
			String idKey,
			String idValue,
			String emailKey,
			String nameKey,
			String jobKey,
			String deptKey,
			String locationKey,
			String startKey
	) {
		Map<String, Object> worker = new LinkedHashMap<>();
		worker.put(idKey, idValue);
		worker.put(emailKey, "sample.worker@example.test");
		worker.put(nameKey, "Sample Worker");
		worker.put(jobKey, "Analyst");
		worker.put(deptKey, "Operations");
		worker.put(locationKey, "Remote");
		worker.put(startKey, "2026-01-15");
		return worker;
	}

}
