package com.platform.hr;

public record HrServiceResponse(
		String code,
		String name,
		String description,
		String center,
		boolean restricted
) {
}
