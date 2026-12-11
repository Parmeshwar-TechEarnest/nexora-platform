package com.platform.catalog;

import com.platform.domain.AccessDecision;

import java.util.Collection;

/**
 * Access evaluation order.
 *
 * <ol>
 *   <li>Table — matching deny refuses; else matching allow permits; else an admin may act; else refuse.</li>
 *   <li>Field — the table must already permit; a matching field deny hides or blocks the field; otherwise the field stays open.</li>
 *   <li>Row — the table must already permit; with no row rules every row is open; a matching row deny refuses;
 *       otherwise a matching row allow is required. List and read apply the same row rules as SQL predicates.</li>
 * </ol>
 */
public final class AccessEvaluation {

	private AccessEvaluation() {
	}

	public static boolean table(Collection<AccessDecision> matching, boolean adminWhenUnset) {
		if (matching == null || matching.isEmpty()) {
			return adminWhenUnset;
		}
		if (matching.stream().anyMatch(decision -> decision == AccessDecision.DENY)) {
			return false;
		}
		if (matching.stream().anyMatch(decision -> decision == AccessDecision.ALLOW)) {
			return true;
		}
		return adminWhenUnset;
	}

	public static boolean field(boolean tableAllowed, Collection<AccessDecision> matchingFieldRules) {
		if (!tableAllowed) {
			return false;
		}
		if (matchingFieldRules == null || matchingFieldRules.isEmpty()) {
			return true;
		}
		return matchingFieldRules.stream().noneMatch(decision -> decision == AccessDecision.DENY);
	}

	public static boolean row(boolean tableAllowed, boolean hasRowRules, boolean denyMatches, boolean allowMatches) {
		if (!tableAllowed) {
			return false;
		}
		if (!hasRowRules) {
			return true;
		}
		if (denyMatches) {
			return false;
		}
		return allowMatches;
	}

}
