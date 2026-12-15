package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import com.platform.conditions.Condition;
import com.platform.conditions.ConditionContext;
import com.platform.conditions.ConditionEvaluator;
import com.platform.domain.CatalogItem;
import com.platform.domain.CatalogItemRepository;
import com.platform.domain.CatalogUiPolicy;
import com.platform.domain.CatalogUiPolicyRepository;
import com.platform.domain.ServiceCatalog;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class CatalogItemUiPolicyService {

	private final CatalogItemRepository itemRepository;
	private final CatalogUiPolicyRepository policyRepository;
	private final ServiceCatalogService catalogService;
	private final JsonMapper json = JsonMapper.builder().build();

	public CatalogItemUiPolicyService(
			CatalogItemRepository itemRepository,
			CatalogUiPolicyRepository policyRepository,
			@Lazy ServiceCatalogService catalogService
	) {
		this.itemRepository = itemRepository;
		this.policyRepository = policyRepository;
		this.catalogService = catalogService;
	}

	@Transactional(readOnly = true)
	public List<UiPolicyResponse> list(PlatformPrincipal principal, UUID itemId) {
		requireItem(principal, itemId);
		return policyRepository.findByItemIdOrderByCreatedAtAsc(itemId).stream()
				.map(this::response)
				.toList();
	}

	@Transactional
	public UiPolicyResponse create(PlatformPrincipal principal, UUID itemId, SaveUiPolicyRequest request) {
		catalogService.requireAdminAccess(principal);
		CatalogItem item = requireItem(principal, itemId);
		List<String> labels = variableLabels(item.getId());
		List<UiPolicyCondition> conditions = normalizeConditions(labels, request);
		String thenField = variableLabel(labels, request == null ? null : request.thenField());
		for (UiPolicyCondition condition : conditions) {
			if (condition.field().equalsIgnoreCase(thenField)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a different variable to change");
			}
		}
		String effect = request == null || request.effect() == null ? "" : request.effect().trim().toUpperCase(Locale.ROOT);
		if (!effect.equals("HIDE") && !effect.equals("REQUIRE") && !effect.equals("READ_ONLY")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose hide, require, or read-only");
		}
		UiPolicyCondition first = conditions.getFirst();
		CatalogUiPolicy policy = new CatalogUiPolicy();
		policy.setId(UUID.randomUUID());
		policy.setInstanceId(principal.getInstanceId());
		policy.setItemId(item.getId());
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
	public PolicyView view(UUID itemId, Map<String, String> submitted) {
		Set<String> hidden = new HashSet<>();
		Set<String> required = new HashSet<>();
		Set<String> readOnly = new HashSet<>();
		for (CatalogUiPolicy policy : policyRepository.findByItemIdOrderByCreatedAtAsc(itemId)) {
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

	boolean isHidden(PolicyView view, String label) {
		return containsLabel(view.hidden(), label);
	}

	boolean isRequired(PolicyView view, String label) {
		return containsLabel(view.required(), label);
	}

	private boolean containsLabel(Set<String> labels, String label) {
		for (String entry : labels) {
			if (entry.equalsIgnoreCase(label)) {
				return true;
			}
		}
		return false;
	}

	private List<UiPolicyCondition> normalizeConditions(List<String> labels, SaveUiPolicyRequest request) {
		List<UiPolicyCondition> requested = request == null || request.conditions() == null
				? List.of()
				: request.conditions();
		List<UiPolicyCondition> normalized = new ArrayList<>();
		for (UiPolicyCondition condition : requested) {
			normalized.add(check(labels, condition));
		}
		if (normalized.isEmpty()) {
			String whenField = variableLabel(labels, request == null ? null : request.whenField());
			String whenValue = request == null || request.whenValue() == null ? "" : request.whenValue().trim();
			if (whenValue.isEmpty() || whenValue.length() > 200) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the value that turns the rule on");
			}
			normalized.add(new UiPolicyCondition(whenField, "is", whenValue));
		}
		return List.copyOf(normalized);
	}

	private UiPolicyCondition check(List<String> labels, UiPolicyCondition condition) {
		String fieldName = condition == null || condition.field() == null ? "" : condition.field().trim();
		String matched = variableLabel(labels, fieldName);
		String operator = condition.operator() == null ? "" : condition.operator().trim();
		if (!operator.equals("is")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose is for each condition");
		}
		String value = condition.value() == null ? "" : condition.value().trim();
		if (value.isEmpty() || value.length() > 200) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the value that turns the rule on");
		}
		return new UiPolicyCondition(matched, "is", value);
	}

	private boolean matches(List<UiPolicyCondition> conditions, Map<String, String> submitted) {
		if (conditions == null || conditions.isEmpty()) {
			return false;
		}
		Map<String, String> keyed = new java.util.HashMap<>();
		if (submitted != null) {
			for (Map.Entry<String, String> entry : submitted.entrySet()) {
				keyed.put(entry.getKey(), entry.getValue() == null ? "" : entry.getValue());
				for (UiPolicyCondition condition : conditions) {
					if (entry.getKey().equalsIgnoreCase(condition.field())) {
						keyed.put(condition.field(), entry.getValue() == null ? "" : entry.getValue());
					}
				}
			}
		}
		List<Condition> shared = conditions.stream()
				.map(condition -> new Condition(condition.field(), condition.operator(), condition.value()))
				.toList();
		return ConditionEvaluator.matchesAll(shared, keyed, ConditionContext.empty());
	}

	private List<UiPolicyCondition> conditionsOf(CatalogUiPolicy policy) {
		if (policy.getConditionsJson() != null && !policy.getConditionsJson().isBlank()) {
			UiPolicyDocument document = json.readValue(policy.getConditionsJson(), UiPolicyDocument.class);
			if (document.conditions() != null && !document.conditions().isEmpty()) {
				return document.conditions();
			}
		}
		return List.of(new UiPolicyCondition(policy.getWhenField(), "is", policy.getWhenValue()));
	}

	private List<String> variableLabels(UUID itemId) {
		return catalogService.effectiveVariableLabels(itemId);
	}

	private String variableLabel(List<String> labels, String requested) {
		String name = requested == null ? "" : requested.trim();
		for (String label : labels) {
			if (label.equalsIgnoreCase(name)) {
				return label;
			}
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a variable on this catalog item");
	}

	private CatalogItem requireItem(PlatformPrincipal principal, UUID itemId) {
		CatalogItem item = itemRepository.findById(itemId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog item not found"));
		ServiceCatalog catalog = item.getCatalog();
		if (!catalog.getInstance().getId().equals(principal.getInstanceId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog item not found");
		}
		return item;
	}

	private UiPolicyResponse response(CatalogUiPolicy policy) {
		List<UiPolicyCondition> conditions = conditionsOf(policy);
		UiPolicyCondition first = conditions.getFirst();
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
