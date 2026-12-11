package com.platform.catalog;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

public final class Names {

	private Names() {
	}

	public static String code(String label) {
		String code = label.trim().toLowerCase(Locale.ROOT)
				.replaceAll("[^a-z0-9]+", "_")
				.replaceAll("^_+|_+$", "");
		if (code.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a name that contains letters or numbers");
		}
		return code;
	}

}
