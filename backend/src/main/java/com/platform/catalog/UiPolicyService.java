package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import com.platform.conditions.Condition;
import com.platform.conditions.ConditionContext;
import com.platform.conditions.ConditionEvaluator;
import com.platform.domain.DataTable;
import com.platform.domain.FieldDefinition;
import com.platform.domain.FieldType;
import com.platform.domain.UiPolicy;
import com.platform.domain.UiPolicyRepository;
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
public class UiPolicyService {

	private final CatalogService catalogService;
	private final UiPolicyRepository policyRepository;
	private final JsonMapper json = JsonMapper.builder().build();

	public UiPolicyService(CatalogService catalogService, UiPolicyRepository policyRepository) {
		this.catalogService = catalogService;
		this.policyRepository = policyRepository;
	}

	@Transactional(readOnly = true)
	public List<UiPolicyResponse> list(PlatformPrincipal principal, UUID tableId) {
		catalogService.requireReadable(principal, tableId);
		return policyRepository.findByTableIdOrderByCreatedAtAsc(tableId).stream()
				.map(this::response)
				.toList();
	}

	@Transactional
	public UiPolicyResponse create(PlatformPrincipal principal, UUID tableId, SaveUiPolicyRequest request) {
		if (principal.getRoles() == null || !principal.getRoles().contains("ADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only an admin can change the form");
		}
		DataTable table = catalogService.requireReadable(principal, tableId);
		List<FieldDefinition> fields = catalogService.fieldsOf(table);
		List<UiPolicyCondition> conditions = normalizeConditions(fields, request);
		String thenField = fieldName(fields, request == null ? null : request.thenField());
		for (UiPolicyCondition condition : conditions) {
			if (condition.field().equals(thenField)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a different field to change");
			}
		}
		String effect = request == null || request.effect() == null ? "" : request.effect().trim().toUpperCase();
		if (!effect.equals("HIDE") && !effect.equals("REQUIRE") && !effect.equals("READ_ONLY")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose hide, require, or read-only");
		}
		UiPolicyCondition first = conditions.get(0);
		UiPolicy policy = new UiPolicy();
		policy.setId(UUID.randomUUID());
		policy.setTable(table);
		policy.setWhenField(first.field());
		policy.setWhenValue(first.value());
		policy.setConditionsJson(json.writeValueAsString(new UiPolicyDocument(conditions)));
		policy.setThenField(thenField);
		policy.setEffect(effect);
		policy.setCreatedAt(Instant.now());
		policyRepository.save(policy);
		return response(policy);
	}

	@Transactional(readOnly = true)
	public PolicyView view(UUID tableId, Map<String, String> submitted) {
		Set<String> hidden = new HashSet<>();
		Set<String> required = new HashSet<>();
		Set<String> readOnly = new HashSet<>();
		for (UiPolicy policy : policyRepository.findByTableIdOrderByCreatedAtAsc(tableId)) {
			if (!matches(conditionsOf(policy), submitted)) {
				continue;
			}
			if ("HIDE".equals(policy.getEffect())) {
				hidden.add(policy.getThenField());
			} else if ("REQUIRE".equals(policy.getEffect())) {
				required.add(policy.getThenField());
			} else if ("READ_ONLY".equals(policy.getEffect())) {
				readOnly.add(policy.getThenField());
			}
		}
		required.removeAll(hidden);
		readOnly.removeAll(hidden);
		return new PolicyView(hidden, required, readOnly);
	}

	private List<UiPolicyCondition> normalizeConditions(List<FieldDefinition> fields, SaveUiPolicyRequest request) {
		List<UiPolicyCondition> requested = request == null || request.conditions() == null
				? List.of()
				: request.conditions();
		List<UiPolicyCondition> normalized = new ArrayList<>();
		for (UiPolicyCondition condition : requested) {
			normalized.add(check(fields, condition));
		}
		if (normalized.isEmpty()) {
			String whenField = fieldName(fields, request == null ? null : request.whenField());
			String whenValue = request == null || request.whenValue() == null ? "" : request.whenValue().trim();
			if (whenValue.isEmpty()) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the value that turns the rule on");
			}
			if (whenValue.length() > 200) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the value that turns the rule on");
			}
			normalized.add(new UiPolicyCondition(whenField, "is", whenValue));
		}
		return List.copyOf(normalized);
	}

	private UiPolicyCondition check(List<FieldDefinition> fields, UiPolicyCondition condition) {
		String fieldName = condition == null || condition.field() == null ? "" : condition.field().trim();
		FieldDefinition field = fields.stream()
				.filter(item -> item.getName().equals(fieldName) && item.getFieldType() != FieldType.JOURNAL)
				.findFirst()
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a field on this table"));
		String operator = condition.operator() == null ? "" : condition.operator().trim();
		if (!operator.equals("is")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose is for each condition");
		}
		String value = condition.value() == null ? "" : condition.value().trim();
		if (value.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the value that turns the rule on");
		}
		if (value.length() > 200) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the value that turns the rule on");
		}
		return new UiPolicyCondition(field.getName(), "is", value);
	}

	private boolean matches(List<UiPolicyCondition> conditions, Map<String, String> submitted) {
		if (conditions == null || conditions.isEmpty()) {
			return false;
		}
		List<Condition> shared = conditions.stream()
				.map(condition -> new Condition(condition.field(), condition.operator(), condition.value()))
				.toList();
		return ConditionEvaluator.matchesAll(shared, submitted, ConditionContext.empty());
	}

	private List<UiPolicyCondition> conditionsOf(UiPolicy policy) {
		if (policy.getConditionsJson() != null && !policy.getConditionsJson().isBlank()) {
			UiPolicyDocument document = json.readValue(policy.getConditionsJson(), UiPolicyDocument.class);
			if (document.conditions() != null && !document.conditions().isEmpty()) {
				return document.conditions();
			}
		}
		return List.of(new UiPolicyCondition(policy.getWhenField(), "is", policy.getWhenValue()));
	}

	private String fieldName(List<FieldDefinition> fields, String requested) {
		String name = requested == null ? "" : requested.trim();
		for (FieldDefinition field : fields) {
			if (field.getName().equals(name)) {
				return field.getName();
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a field on this table");
	}

	private UiPolicyResponse response(UiPolicy policy) {
		List<UiPolicyCondition> conditions = conditionsOf(policy);
		UiPolicyCondition first = conditions.get(0);
		return new UiPolicyResponse(
				policy.getId(),
				first.field(),
				first.value(),
				conditions,
				policy.getThenField(),
				policy.getEffect()
		);
	}

}
