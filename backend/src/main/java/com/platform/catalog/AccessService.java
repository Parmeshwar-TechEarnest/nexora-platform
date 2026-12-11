package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import com.platform.conditions.Condition;
import com.platform.conditions.ConditionContext;
import com.platform.conditions.ConditionDocument;
import com.platform.conditions.ConditionEvaluator;
import com.platform.conditions.ConditionSql;
import com.platform.conditions.SqlPredicate;
import com.platform.domain.AccessDecision;
import com.platform.domain.AccessOperation;
import com.platform.domain.AccessRule;
import com.platform.domain.AccessRuleRepository;
import com.platform.domain.AccessSubject;
import com.platform.domain.DataTable;
import com.platform.domain.DataTableRepository;
import com.platform.domain.PlatformGroup;
import com.platform.domain.PlatformGroupRepository;
import com.platform.domain.RoleDefinitionRepository;
import com.platform.domain.RowCondition;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AccessService {

	private final AccessRuleRepository ruleRepository;
	private final DataTableRepository tableRepository;
	private final PlatformGroupRepository groupRepository;
	private final RoleDefinitionRepository roleRepository;
	private final JsonMapper json = JsonMapper.builder().build();

	public AccessService(
			AccessRuleRepository ruleRepository,
			DataTableRepository tableRepository,
			PlatformGroupRepository groupRepository,
			RoleDefinitionRepository roleRepository
	) {
		this.ruleRepository = ruleRepository;
		this.tableRepository = tableRepository;
		this.groupRepository = groupRepository;
		this.roleRepository = roleRepository;
	}

	@Transactional
	public void allowGroup(DataTable table, PlatformGroup group, AccessOperation... operations) {
		for (AccessOperation operation : operations) {
			AccessRule rule = new AccessRule();
			rule.setId(UUID.randomUUID());
			rule.setTable(table);
			rule.setOperation(operation);
			rule.setDecision(AccessDecision.ALLOW);
			rule.setSubjectKind(AccessSubject.GROUP);
			rule.setGroup(group);
			rule.setCreatedAt(Instant.now());
			ruleRepository.save(rule);
		}
	}

	@Transactional(readOnly = true)
	public List<AccessRuleResponse> list(DataTable table) {
		return ruleRepository.findForTable(table.getId()).stream().map(this::toResponse).toList();
	}

	@Transactional
	public AccessRuleResponse add(DataTable table, SaveAccessRuleRequest request, Set<String> fieldNames) {
		DataTable managed = tableRepository.findDetailed(table.getId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Table not found"));
		String fieldName = blank(request.fieldName()) ? null : request.fieldName().trim();
		List<Condition> conditions = normalizeConditions(request.conditions(), fieldNames);
		boolean hasRow = request.rowCondition() != null || !conditions.isEmpty();
		if (fieldName != null && hasRow) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A rule applies to a field or a row");
		}
		if (fieldName != null && !fieldNames.contains(fieldName)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a field on this table");
		}
		if (request.rowCondition() != null && !conditions.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a saved row rule or field conditions");
		}
		AccessRule rule = new AccessRule();
		rule.setId(UUID.randomUUID());
		rule.setTable(managed);
		rule.setOperation(request.operation());
		rule.setDecision(request.decision());
		rule.setSubjectKind(request.subjectKind());
		rule.setFieldName(fieldName);
		rule.setRowCondition(request.rowCondition());
		if (!conditions.isEmpty()) {
			rule.setRowConditionsJson(json.writeValueAsString(new ConditionDocument(conditions)));
		}
		rule.setCreatedAt(Instant.now());
		if (request.subjectKind() == AccessSubject.ROLE) {
			String role = request.roleName() == null ? "" : request.roleName().trim().toUpperCase();
			UUID instanceId = managed.getApplication().getInstance().getId();
			if (roleRepository.findByInstanceIdAndCode(instanceId, role).isEmpty()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a role in this instance");
			}
			rule.setRoleName(role);
		} else {
			if (request.groupId() == null || !groupRepository.existsByIdAndInstanceId(request.groupId(), managed.getApplication().getInstance().getId())) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a group in this instance");
			}
			rule.setGroup(groupRepository.getReferenceById(request.groupId()));
		}
		ruleRepository.save(rule);
		return toResponse(ruleRepository.findForTable(table.getId()).stream()
				.filter(saved -> saved.getId().equals(rule.getId()))
				.findFirst()
				.orElse(rule));
	}

	@Transactional
	public void delete(DataTable table, UUID ruleId) {
		AccessRule rule = ruleRepository.findById(ruleId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rule not found"));
		if (!rule.getTable().getId().equals(table.getId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Rule not found");
		}
		ruleRepository.delete(rule);
	}

	@Transactional(readOnly = true)
	public boolean can(PlatformPrincipal principal, DataTable table, AccessOperation operation) {
		List<AccessDecision> matching = rules(table.getId(), operation).stream()
				.filter(rule -> rule.getFieldName() == null && !hasRowLimit(rule))
				.filter(rule -> matches(principal, rule))
				.map(AccessRule::getDecision)
				.toList();
		return AccessEvaluation.table(matching, isAdmin(principal));
	}

	@Transactional(readOnly = true)
	public boolean canField(PlatformPrincipal principal, DataTable table, AccessOperation operation, String fieldName) {
		List<AccessDecision> matching = rules(table.getId(), operation).stream()
				.filter(rule -> fieldName.equals(rule.getFieldName()) && !hasRowLimit(rule))
				.filter(rule -> matches(principal, rule))
				.map(AccessRule::getDecision)
				.toList();
		return AccessEvaluation.field(can(principal, table, operation), matching);
	}

	@Transactional(readOnly = true)
	public boolean canRow(PlatformPrincipal principal, DataTable table, AccessOperation operation, Map<String, String> values) {
		List<AccessRule> mine = rowRules(principal, table, operation);
		ConditionContext context = new ConditionContext(principal.getUserId(), groupsOf(principal));
		boolean denyMatches = mine.stream().anyMatch(rule -> rule.getDecision() == AccessDecision.DENY && conditionMatches(rule, values, context));
		boolean allowMatches = mine.stream().anyMatch(rule -> rule.getDecision() == AccessDecision.ALLOW && conditionMatches(rule, values, context));
		return AccessEvaluation.row(can(principal, table, operation), !mine.isEmpty(), denyMatches, allowMatches);
	}

	@Transactional(readOnly = true)
	public SqlPredicate rowPredicate(PlatformPrincipal principal, DataTable table, AccessOperation operation, Set<String> fieldNames) {
		if (!can(principal, table, operation)) {
			return SqlPredicate.never();
		}
		List<AccessRule> mine = rowRules(principal, table, operation);
		if (mine.isEmpty()) {
			return SqlPredicate.none();
		}
		ConditionContext context = new ConditionContext(principal.getUserId(), groupsOf(principal));
		List<SqlPredicate> allows = new ArrayList<>();
		List<SqlPredicate> denies = new ArrayList<>();
		for (AccessRule rule : mine) {
			SqlPredicate part = ConditionSql.andAll(conditionsOf(rule), context, fieldNames);
			if (rule.getDecision() == AccessDecision.DENY) {
				denies.add(part);
			} else {
				allows.add(part);
			}
		}
		SqlPredicate allow = allows.isEmpty() ? SqlPredicate.never() : SqlPredicate.or(allows);
		if (denies.isEmpty()) {
			return allow;
		}
		return SqlPredicate.and(allow, SqlPredicate.not(SqlPredicate.or(denies)));
	}

	private List<AccessRule> rowRules(PlatformPrincipal principal, DataTable table, AccessOperation operation) {
		return rules(table.getId(), operation).stream()
				.filter(this::hasRowLimit)
				.filter(rule -> rule.getFieldName() == null)
				.filter(rule -> matches(principal, rule))
				.toList();
	}

	private boolean matches(PlatformPrincipal principal, AccessRule rule) {
		if (rule.getSubjectKind() == AccessSubject.ROLE) {
			return principal.getRoles().contains(rule.getRoleName());
		}
		return rule.getGroup() != null && groupsOf(principal).contains(rule.getGroup().getId());
	}

	private boolean conditionMatches(AccessRule rule, Map<String, String> values, ConditionContext context) {
		return ConditionEvaluator.matchesAll(conditionsOf(rule), values, context);
	}

	private boolean hasRowLimit(AccessRule rule) {
		return rule.getRowCondition() != null
				|| (rule.getRowConditionsJson() != null && !rule.getRowConditionsJson().isBlank());
	}

	private List<Condition> conditionsOf(AccessRule rule) {
		if (rule.getRowConditionsJson() != null && !rule.getRowConditionsJson().isBlank()) {
			ConditionDocument document = json.readValue(rule.getRowConditionsJson(), ConditionDocument.class);
			if (document.conditions() != null && !document.conditions().isEmpty()) {
				return document.conditions();
			}
		}
		return switch (rule.getRowCondition()) {
			case OPENED_FOR_ME -> ConditionEvaluator.fromOpenedForMe();
			case ASSIGNMENT_GROUP -> ConditionEvaluator.fromAssignmentGroup();
			case PUBLISHED -> ConditionEvaluator.fromPublished();
			case null -> List.of();
		};
	}

	private List<Condition> normalizeConditions(List<Condition> requested, Set<String> fieldNames) {
		if (requested == null || requested.isEmpty()) {
			return List.of();
		}
		List<Condition> normalized = new ArrayList<>();
		for (Condition condition : requested) {
			String field = condition == null || condition.field() == null ? "" : condition.field().trim();
			if (!fieldNames.contains(field)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a field on this table");
			}
			String operator = condition.operator() == null ? "" : condition.operator().trim();
			if (!ConditionEvaluator.OPERATORS.contains(operator)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a filter");
			}
			String value = condition.value() == null ? "" : condition.value().trim();
			if (ConditionEvaluator.requiresValue(operator) && value.isEmpty()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a value to filter by");
			}
			normalized.add(new Condition(field, operator, value));
		}
		return List.copyOf(normalized);
	}

	public ConditionContext contextOf(PlatformPrincipal principal) {
		return new ConditionContext(principal.getUserId(), groupsOf(principal));
	}

	private Set<UUID> groupsOf(PlatformPrincipal principal) {
		return new HashSet<>(groupRepository.findIdsForMember(principal.getUserId(), principal.getInstanceId()));
	}

	private List<AccessRule> rules(UUID tableId, AccessOperation operation) {
		return ruleRepository.findForTable(tableId).stream()
				.filter(rule -> rule.getOperation() == operation)
				.toList();
	}

	private boolean isAdmin(PlatformPrincipal principal) {
		return "ADMIN".equals(principal.getRole()) || principal.getRoles().contains("ADMIN");
	}

	private AccessRuleResponse toResponse(AccessRule rule) {
		PlatformGroup group = rule.getGroup();
		List<Condition> conditions = storedConditions(rule);
		if (conditions.isEmpty() && rule.getRowCondition() != null) {
			conditions = conditionsOf(rule);
		}
		return new AccessRuleResponse(
				rule.getId(),
				rule.getOperation(),
				rule.getDecision(),
				rule.getSubjectKind(),
				rule.getRoleName(),
				group == null ? null : group.getId(),
				group == null ? null : group.getName(),
				rule.getFieldName(),
				rule.getRowCondition(),
				conditions,
				rule.getCreatedAt()
		);
	}

	private List<Condition> storedConditions(AccessRule rule) {
		if (rule.getRowConditionsJson() == null || rule.getRowConditionsJson().isBlank()) {
			return List.of();
		}
		ConditionDocument document = json.readValue(rule.getRowConditionsJson(), ConditionDocument.class);
		if (document.conditions() == null || document.conditions().isEmpty()) {
			return List.of();
		}
		return document.conditions();
	}

	private static boolean blank(String value) {
		return value == null || value.isBlank();
	}

}
