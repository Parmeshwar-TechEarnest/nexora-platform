package com.platform.catalog;

import com.platform.conditions.Condition;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessSubject;
import com.platform.domain.RowCondition;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record SaveAccessRuleRequest(
		@NotNull AccessOperation operation,
		@NotNull AccessDecision decision,
		@NotNull AccessSubject subjectKind,
		String roleName,
		UUID groupId,
		String fieldName,
		RowCondition rowCondition,
		List<Condition> conditions
) {
}
