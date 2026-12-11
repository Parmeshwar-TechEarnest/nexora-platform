package com.platform.catalog;

import java.util.List;

public record FormLayoutResponse(
		List<SectionResponse> sections
) {

	public record SectionResponse(String name, List<String> fields) {
	}

}
