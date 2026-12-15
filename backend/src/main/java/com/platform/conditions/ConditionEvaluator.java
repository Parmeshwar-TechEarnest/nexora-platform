package com.platform.conditions;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ConditionEvaluator {

	public static final String ME = "__me__";
	public static final String MY_GROUPS = "__my_groups__";

	public static final Set<String> OPERATORS = Set.of(
			"contains", "is", "is not", "starts with", "is empty", "is not empty", "greater than", "less than"
	);

	private ConditionEvaluator() {
	}

	public static boolean requiresValue(String operator) {
		return !"is empty".equals(operator) && !"is not empty".equals(operator);
	}

	/**
	 * Groups are AND'd; conditions joined with {@code or=true} are OR'd within a group
	 * (same shape as list filters and reports).
	 */
	public static boolean matchesAll(Collection<Condition> conditions, Map<String, String> values, ConditionContext context) {
		if (conditions == null || conditions.isEmpty()) {
			return false;
		}
		ConditionContext safe = context == null ? ConditionContext.empty() : context;
		Map<String, String> row = values == null ? Map.of() : values;
		for (List<Condition> group : groups(conditions)) {
			boolean any = false;
			for (Condition condition : group) {
				if (matches(condition, row, safe)) {
					any = true;
					break;
				}
			}
			if (!any) {
				return false;
			}
		}
		return true;
	}

	public static List<List<Condition>> groups(Collection<Condition> conditions) {
		List<List<Condition>> groups = new ArrayList<>();
		if (conditions == null || conditions.isEmpty()) {
			return groups;
		}
		List<Condition> current = new ArrayList<>();
		for (Condition condition : conditions) {
			if (current.isEmpty() || condition.orJoin()) {
				current.add(condition);
			} else {
				groups.add(current);
				current = new ArrayList<>();
				current.add(condition);
			}
		}
		if (!current.isEmpty()) {
			groups.add(current);
		}
		return groups;
	}

	public static boolean matches(Condition condition, Map<String, String> values, ConditionContext context) {
		if (condition == null || condition.field() == null || condition.field().isBlank()) {
			return false;
		}
		String operator = condition.operator() == null ? "" : condition.operator().trim();
		if (!OPERATORS.contains(operator)) {
			return false;
		}
		String left = values.getOrDefault(condition.field(), "");
		if (left == null) {
			left = "";
		}
		left = left.trim();
		String right = condition.value() == null ? "" : condition.value().trim();
		return switch (operator) {
			case "is empty" -> left.isEmpty();
			case "is not empty" -> !left.isEmpty();
			case "contains" -> left.toLowerCase(Locale.ROOT).contains(right.toLowerCase(Locale.ROOT));
			case "starts with" -> left.toLowerCase(Locale.ROOT).startsWith(right.toLowerCase(Locale.ROOT));
			case "is" -> same(left, right, context);
			case "is not" -> !same(left, right, context);
			case "greater than" -> compare(left, right) > 0;
			case "less than" -> !left.isEmpty() && compare(left, right) < 0;
			default -> false;
		};
	}

	public static List<Condition> fromOpenedForMe() {
		return List.of(new Condition("opened_for", "is", ME));
	}

	public static List<Condition> fromAssignmentGroup() {
		return List.of(new Condition("assignment_group", "is", MY_GROUPS));
	}

	public static List<Condition> fromPublished() {
		return List.of(new Condition("published", "is", "Yes"));
	}

	private static boolean same(String left, String right, ConditionContext context) {
		if (ME.equals(right)) {
			return context.userId() != null && left.equals(context.userId().toString());
		}
		if (MY_GROUPS.equals(right)) {
			if (left.isEmpty() || context.groupIds() == null || context.groupIds().isEmpty()) {
				return false;
			}
			try {
				return context.groupIds().contains(UUID.fromString(left));
			} catch (IllegalArgumentException exception) {
				return false;
			}
		}
		if (isNumber(left) && isNumber(right)) {
			return Double.compare(Double.parseDouble(left), Double.parseDouble(right)) == 0;
		}
		return left.equalsIgnoreCase(right);
	}

	private static int compare(String left, String right) {
		if (isNumber(left) && isNumber(right)) {
			return Double.compare(Double.parseDouble(left), Double.parseDouble(right));
		}
		return left.toLowerCase(Locale.ROOT).compareTo(right.toLowerCase(Locale.ROOT));
	}

	private static boolean isNumber(String value) {
		if (value == null || value.isBlank()) {
			return false;
		}
		try {
			Double.parseDouble(value);
			return true;
		} catch (NumberFormatException exception) {
			return false;
		}
	}

}
