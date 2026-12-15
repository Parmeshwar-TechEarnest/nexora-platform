package com.platform.hris;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class HrisAdapterRegistry {

	private final Map<String, HrisAdapter> byCode = new LinkedHashMap<>();

	public HrisAdapterRegistry(List<HrisAdapter> adapters) {
		for (HrisAdapter adapter : adapters) {
			byCode.put(adapter.code().toLowerCase(Locale.ROOT), adapter);
		}
	}

	public HrisAdapter require(String provider) {
		String key = provider == null ? "" : provider.trim().toLowerCase(Locale.ROOT);
		HrisAdapter adapter = byCode.get(key);
		if (adapter == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown HRIS provider " + provider);
		}
		return adapter;
	}

	public List<HrisAdapter> all() {
		return List.copyOf(byCode.values());
	}

}
