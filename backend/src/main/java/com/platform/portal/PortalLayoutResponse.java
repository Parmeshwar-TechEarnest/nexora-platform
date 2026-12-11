package com.platform.portal;

import java.util.List;
import java.util.UUID;

public record PortalLayoutResponse(List<PageResponse> pages) {

	public record PageResponse(
			UUID id,
			String title,
			String slug,
			String navLabel,
			int sortOrder,
			List<SectionResponse> sections
	) {
	}

	public record SectionResponse(
			UUID id,
			String kind,
			String title,
			String body,
			int sortOrder
	) {
	}

}
