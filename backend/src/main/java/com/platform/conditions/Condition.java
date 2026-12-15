package com.platform.conditions;

public record Condition(String field, String operator, String value, Boolean or) {

	public Condition(String field, String operator, String value) {
		this(field, operator, value, Boolean.FALSE);
	}

	public boolean orJoin() {
		return Boolean.TRUE.equals(or);
	}

}
