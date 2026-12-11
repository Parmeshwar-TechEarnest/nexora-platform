package com.platform.applications;

import java.util.List;

public record PackageContentsResponse(
		String code,
		int version,
		List<ItemResponse> catalogItems,
		List<ItemResponse> flows,
		List<ItemResponse> notifications,
		List<ItemResponse> slas
) {

	public record ItemResponse(String name, String detail) {
	}

}
