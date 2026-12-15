package com.platform.conditions;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConditionSqlTest {

	@Test
	void buildsParameterizedPredicatesForSharedOperators() {
		UUID userId = UUID.fromString("11111111-1111-1111-1111-111111111111");
		UUID groupId = UUID.fromString("22222222-2222-2222-2222-222222222222");
		ConditionContext context = new ConditionContext(userId, Set.of(groupId));
		Set<String> fields = Set.of("category", "opened_for", "assignment_group", "title");

		SqlPredicate category = ConditionSql.andAll(List.of(new Condition("category", "is", "Access")), context, fields);
		assertEquals("LOWER(CAST(\"category\" AS TEXT)) = LOWER(?)", category.sql());
		assertEquals(List.of("Access"), category.args());

		SqlPredicate mine = ConditionSql.andAll(ConditionEvaluator.fromOpenedForMe(), context, fields);
		assertTrue(mine.sql().contains("\"opened_for\""));
		assertEquals(List.of(userId.toString()), mine.args());

		SqlPredicate groups = ConditionSql.andAll(ConditionEvaluator.fromAssignmentGroup(), context, fields);
		assertTrue(groups.sql().contains(" IN ("));
		assertEquals(List.of(groupId), groups.args());

		SqlPredicate contains = ConditionSql.andAll(List.of(new Condition("title", "contains", "a_b%")), context, fields);
		assertTrue(contains.sql().contains("ILIKE"));
		assertEquals(List.of("%a\\_b\\%%"), contains.args());

		assertEquals("1 = 0", ConditionSql.andAll(List.of(new Condition("missing", "is", "x")), context, fields).sql());
		assertEquals("1 = 0", ConditionSql.andAll(List.of(new Condition("hack;drop", "is", "x")), context, Set.of("hack;drop")).sql());
		assertFalse(ConditionSql.andAll(List.of(new Condition("hack;drop", "is", "x")), context, Set.of("hack;drop")).sql().contains("drop"));

		SqlPredicate orGroup = ConditionSql.andAll(List.of(
				new Condition("category", "is", "Access", false),
				new Condition("category", "is", "Hardware", true)
		), context, fields);
		assertTrue(orGroup.sql().contains(" OR "));
		assertEquals(List.of("Access", "Hardware"), orGroup.args());
	}

}
