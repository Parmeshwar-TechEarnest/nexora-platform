package com.platform.catalog;

import com.platform.domain.AccessDecision;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccessEvaluationTest {

	@Test
	void tableDenyWinsThenAllowThenAdminWhenUnset() {
		assertFalse(AccessEvaluation.table(List.of(AccessDecision.ALLOW, AccessDecision.DENY), false));
		assertTrue(AccessEvaluation.table(List.of(AccessDecision.ALLOW), false));
		assertFalse(AccessEvaluation.table(List.of(), false));
		assertTrue(AccessEvaluation.table(List.of(), true));
	}

	@Test
	void fieldRequiresTableAllowAndHonorsFieldDeny() {
		assertFalse(AccessEvaluation.field(false, List.of()));
		assertTrue(AccessEvaluation.field(true, List.of()));
		assertTrue(AccessEvaluation.field(true, List.of(AccessDecision.ALLOW)));
		assertFalse(AccessEvaluation.field(true, List.of(AccessDecision.DENY)));
		assertFalse(AccessEvaluation.field(true, List.of(AccessDecision.ALLOW, AccessDecision.DENY)));
	}

	@Test
	void rowRequiresAllowWhenRulesExistAndDenyWins() {
		assertFalse(AccessEvaluation.row(false, false, false, false));
		assertTrue(AccessEvaluation.row(true, false, false, false));
		assertFalse(AccessEvaluation.row(true, true, true, true));
		assertTrue(AccessEvaluation.row(true, true, false, true));
		assertFalse(AccessEvaluation.row(true, true, false, false));
	}

}
