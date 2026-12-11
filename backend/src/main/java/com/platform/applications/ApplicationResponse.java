package com.platform.applications;

public record ApplicationResponse(
		String code,
		String name,
		String description,
		boolean licensed,
		boolean installable,
		boolean installed,
		int version,
		int latestVersion
) {
}
