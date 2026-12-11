package com.platform.conditions;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public record SqlPredicate(String sql, List<Object> args) {

	public static SqlPredicate none() {
		return new SqlPredicate("", List.of());
	}

	public static SqlPredicate never() {
		return new SqlPredicate("1 = 0", List.of());
	}

	public boolean empty() {
		return sql == null || sql.isBlank();
	}

	public static SqlPredicate or(Collection<SqlPredicate> parts) {
		List<SqlPredicate> usable = parts == null ? List.of() : parts.stream().filter(part -> part != null && !part.empty()).toList();
		if (usable.isEmpty()) {
			return never();
		}
		if (usable.size() == 1) {
			return usable.get(0);
		}
		StringBuilder sql = new StringBuilder("(");
		List<Object> args = new ArrayList<>();
		for (int index = 0; index < usable.size(); index++) {
			if (index > 0) {
				sql.append(" OR ");
			}
			sql.append("(").append(usable.get(index).sql()).append(")");
			args.addAll(usable.get(index).args());
		}
		sql.append(")");
		return new SqlPredicate(sql.toString(), List.copyOf(args));
	}

	public static SqlPredicate and(SqlPredicate left, SqlPredicate right) {
		if (left == null || left.empty()) {
			return right == null ? none() : right;
		}
		if (right == null || right.empty()) {
			return left;
		}
		List<Object> args = new ArrayList<>(left.args());
		args.addAll(right.args());
		return new SqlPredicate("(" + left.sql() + ") AND (" + right.sql() + ")", List.copyOf(args));
	}

	public static SqlPredicate not(SqlPredicate predicate) {
		if (predicate == null || predicate.empty()) {
			return none();
		}
		return new SqlPredicate("NOT (" + predicate.sql() + ")", List.copyOf(predicate.args()));
	}

}
