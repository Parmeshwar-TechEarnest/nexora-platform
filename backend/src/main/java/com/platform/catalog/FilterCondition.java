package com.platform.catalog;

public record FilterCondition(String field, String operator, String value, Boolean or) {

	public FilterCondition(String field, String operator, String value) {
		this(field, operator, value, Boolean.FALSE);
	}

}
