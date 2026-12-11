package com.platform.applications;

import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PackageDocuments {

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	public String write(PackageDocument document) {
		return jsonMapper.writeValueAsString(document);
	}

	public PackageDocument read(String json) {
		return jsonMapper.readValue(json, PackageDocument.class);
	}

}
