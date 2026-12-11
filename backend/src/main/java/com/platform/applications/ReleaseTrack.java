package com.platform.applications;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Set;

public final class ReleaseTrack {

	public static final String STABLE = "STABLE";
	public static final String EARLY = "EARLY";
	public static final Set<String> ALL = Set.of(STABLE, EARLY);

	private ReleaseTrack() {
	}

	public static String normalize(String value) {
		String track = value == null || value.isBlank() ? STABLE : value.trim().toUpperCase(Locale.ROOT);
		if (!ALL.contains(track)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose STABLE or EARLY");
		}
		return track;
	}

	public static Set<String> allowedForInstance(String instanceTrack) {
		String track = normalize(instanceTrack);
		if (EARLY.equals(track)) {
			return Set.of(STABLE, EARLY);
		}
		return Set.of(STABLE);
	}

}
