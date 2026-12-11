package com.platform.applications;

public record PackageVersionResponse(
		String code,
		int version,
		String name,
		String description,
		String releaseTrack,
		int tables,
		int roles,
		int catalogItems,
		int flows,
		int notifications,
		int slas
) {
}
