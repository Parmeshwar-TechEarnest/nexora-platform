package com.platform.catalog;

import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class JsonValues {

	private static final TypeReference<LinkedHashMap<String, String>> STRING_MAP = new TypeReference<>() {
	};

	private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
	};

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	public String writeMap(Map<String, String> values) {
		return jsonMapper.writeValueAsString(values);
	}

	public Map<String, String> readMap(String json) {
		return jsonMapper.readValue(json, STRING_MAP);
	}

	public String writeList(List<String> values) {
		return jsonMapper.writeValueAsString(values);
	}

	public List<String> readList(String json) {
		if (json == null || json.isBlank()) {
			return List.of();
		}
		return List.copyOf(jsonMapper.readValue(json, STRING_LIST));
	}

	public List<String> copyList(List<String> values) {
		return values == null ? List.of() : new ArrayList<>(values);
	}

}
