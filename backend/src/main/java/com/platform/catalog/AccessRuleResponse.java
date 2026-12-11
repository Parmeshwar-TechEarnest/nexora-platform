package com.platform.catalog;

import com.platform.conditions.Condition;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.RowCondition;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AccessRuleResponse(
		UUID id,
		AccessOperation operation,
		AccessDecision decision,
		AccessSubject subjectKind,
		String roleName,
		UUID groupId,
		String groupName,
		String fieldName,
		RowCondition rowCondition,
		List<Condition> conditions,
		Instant createdAt
) {
}
