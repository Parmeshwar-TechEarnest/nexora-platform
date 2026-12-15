package com.platform.conditions;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConditionEvaluatorTest {

	@Test
	void listOperatorsMatchRowValuesAndSpecialTokens() {
		UUID userId = UUID.fromString("11111111-1111-1111-1111-111111111111");
		UUID groupId = UUID.fromString("22222222-2222-2222-2222-222222222222");
		ConditionContext context = new ConditionContext(userId, Set.of(groupId));

		assertTrue(ConditionEvaluator.matchesAll(
				List.of(new Condition("category", "is", "Access")),
				Map.of("category", "Access"),
				ConditionContext.empty()
		));
		assertFalse(ConditionEvaluator.matchesAll(
				List.of(new Condition("category", "is", "Access")),
				Map.of("category", "Hardware"),
				ConditionContext.empty()
		));
		assertTrue(ConditionEvaluator.matchesAll(
				List.of(new Condition("title", "contains", "badge")),
				Map.of("title", "Visitor badge"),
				ConditionContext.empty()
		));
		assertTrue(ConditionEvaluator.matchesAll(
				ConditionEvaluator.fromOpenedForMe(),
				Map.of("opened_for", userId.toString()),
				context
		));
		assertFalse(ConditionEvaluator.matchesAll(
				ConditionEvaluator.fromOpenedForMe(),
				Map.of("opened_for", UUID.randomUUID().toString()),
				context
		));
		assertTrue(ConditionEvaluator.matchesAll(
				ConditionEvaluator.fromAssignmentGroup(),
				Map.of("assignment_group", groupId.toString()),
				context
		));
		assertTrue(ConditionEvaluator.matchesAll(
				ConditionEvaluator.fromPublished(),
				Map.of("published", "Yes"),
				ConditionContext.empty()
		));
	}

	@Test
	void orGroupsMatchLikeReportFilters() {
		List<Condition> query = List.of(
				new Condition("state", "is", "New", false),
				new Condition("state", "is", "In Progress", true),
				new Condition("priority", "is", "1 - Critical", false)
		);
		assertTrue(ConditionEvaluator.matchesAll(
				query,
				Map.of("state", "New", "priority", "1 - Critical"),
				ConditionContext.empty()
		));
		assertTrue(ConditionEvaluator.matchesAll(
				query,
				Map.of("state", "In Progress", "priority", "1 - Critical"),
				ConditionContext.empty()
		));
		assertFalse(ConditionEvaluator.matchesAll(
				query,
				Map.of("state", "Closed", "priority", "1 - Critical"),
				ConditionContext.empty()
		));
		assertFalse(ConditionEvaluator.matchesAll(
				query,
				Map.of("state", "New", "priority", "4 - Low"),
				ConditionContext.empty()
		));
		assertEquals(2, ConditionEvaluator.groups(query).size());
	}

}
