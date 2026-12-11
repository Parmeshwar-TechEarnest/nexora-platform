package com.platform.catalog;

public record ListQuery(
		String sortColumn,
		boolean ascending,
		String filterColumn,
		Object filterValue
) {

	static ListQuery newestFirst() {
		return new ListQuery(null, false, null, null);
	}

}
