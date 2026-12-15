package com.platform.conditions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class ConditionSql {

	private ConditionSql() {
	}

	public static SqlPredicate andAll(List<Condition> conditions, ConditionContext context, Set<String> allowedFields) {
		if (conditions == null || conditions.isEmpty()) {
			return SqlPredicate.never();
		}
		SqlPredicate combined = null;
		for (List<Condition> group : ConditionEvaluator.groups(conditions)) {
			List<SqlPredicate> parts = new ArrayList<>();
			for (Condition condition : group) {
				parts.add(one(condition, context, allowedFields));
			}
			SqlPredicate groupPredicate = SqlPredicate.or(parts);
			combined = combined == null ? groupPredicate : SqlPredicate.and(combined, groupPredicate);
		}
		return combined == null ? SqlPredicate.never() : combined;
	}

	private static SqlPredicate one(Condition condition, ConditionContext context, Set<String> allowedFields) {
		if (condition == null || condition.field() == null || condition.field().isBlank()) {
			return SqlPredicate.never();
		}
		String field = condition.field().trim();
		if (allowedFields == null || !allowedFields.contains(field) || !field.matches("[a-z0-9_]{1,63}")) {
			return SqlPredicate.never();
		}
		String operator = condition.operator() == null ? "" : condition.operator().trim();
		if (!ConditionEvaluator.OPERATORS.contains(operator)) {
			return SqlPredicate.never();
		}
		String column = "\"" + field + "\"";
		String text = "CAST(" + column + " AS TEXT)";
		String right = condition.value() == null ? "" : condition.value().trim();
		ConditionContext safe = context == null ? ConditionContext.empty() : context;
		return switch (operator) {
			case "is empty" -> new SqlPredicate("(" + column + " IS NULL OR TRIM(" + text + ") = '')", List.of());
			case "is not empty" -> new SqlPredicate("(" + column + " IS NOT NULL AND TRIM(" + text + ") <> '')", List.of());
			case "contains" -> new SqlPredicate(text + " ILIKE ? ESCAPE '\\'", List.of("%" + like(right) + "%"));
			case "starts with" -> new SqlPredicate(text + " ILIKE ? ESCAPE '\\'", List.of(like(right) + "%"));
			case "is" -> equalsSql(column, text, right, safe, false);
			case "is not" -> equalsSql(column, text, right, safe, true);
			case "greater than" -> new SqlPredicate(text + " > ?", List.of(right));
			case "less than" -> new SqlPredicate("(" + column + " IS NOT NULL AND TRIM(" + text + ") <> '' AND " + text + " < ?)", List.of(right));
			default -> SqlPredicate.never();
		};
	}

	private static SqlPredicate equalsSql(String column, String text, String right, ConditionContext context, boolean negated) {
		if (ConditionEvaluator.ME.equals(right)) {
			if (context.userId() == null) {
				return negated ? SqlPredicate.none() : SqlPredicate.never();
			}
			String sql = text + " = ?";
			SqlPredicate match = new SqlPredicate(sql, List.of(context.userId().toString()));
			return negated ? SqlPredicate.not(match) : match;
		}
		if (ConditionEvaluator.MY_GROUPS.equals(right)) {
			if (context.groupIds() == null || context.groupIds().isEmpty()) {
				return negated ? SqlPredicate.none() : SqlPredicate.never();
			}
			List<Object> args = new ArrayList<>();
			StringBuilder sql = new StringBuilder(column + " IN (");
			int index = 0;
			for (UUID groupId : context.groupIds()) {
				if (index > 0) {
					sql.append(", ");
				}
				sql.append("?");
				args.add(groupId);
				index++;
			}
			sql.append(")");
			SqlPredicate match = new SqlPredicate(sql.toString(), List.copyOf(args));
			return negated ? SqlPredicate.not(match) : match;
		}
		String sql = "LOWER(" + text + ") = LOWER(?)";
		SqlPredicate match = new SqlPredicate(sql, List.of(right));
		return negated ? SqlPredicate.not(match) : match;
	}

	private static String like(String value) {
		return value
				.replace("\\", "\\\\")
				.replace("%", "\\%")
				.replace("_", "\\_")
				.toLowerCase(Locale.ROOT);
	}

}
