package com.platform.behavior;

import com.platform.auth.PlatformPrincipal;
import com.platform.domain.AssignmentRule;
import com.platform.domain.AssignmentRuleRepository;
import com.platform.domain.PlatformUser;
import com.platform.domain.PlatformUserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/assignment-rules")
public class AssignmentRoutingController {

	private final AssignmentRuleRepository rules;
	private final PlatformUserRepository users;

	public AssignmentRoutingController(AssignmentRuleRepository rules, PlatformUserRepository users) {
		this.rules = rules;
		this.users = users;
	}

	@GetMapping
	public List<AssignmentRule> list(Authentication authentication) {
		PlatformPrincipal principal = requireAdmin(authentication);
		return rules.findByInstanceIdOrderByPriorityOrderAscNameAsc(principal.getInstanceId());
	}

	@PostMapping
	public AssignmentRule create(Authentication authentication, @Valid @RequestBody CreateRuleRequest request) {
		PlatformPrincipal principal = requireAdmin(authentication);
		AssignmentRule rule = new AssignmentRule();
		rule.setId(UUID.randomUUID());
		rule.setInstanceId(principal.getInstanceId());
		rule.setName(request.name().trim());
		rule.setTableId(request.tableId());
		rule.setConditionField(request.conditionField() == null ? "" : request.conditionField().trim());
		rule.setConditionValue(request.conditionValue() == null ? "" : request.conditionValue().trim());
		rule.setStrategy(request.strategy() == null || request.strategy().isBlank() ? "ROUND_ROBIN" : request.strategy().trim().toUpperCase());
		rule.setTargetGroup(request.targetGroup() == null ? "" : request.targetGroup().trim());
		rule.setRequiredSkill(request.requiredSkill() == null ? "" : request.requiredSkill().trim());
		rule.setPriorityOrder(request.priorityOrder() <= 0 ? 100 : request.priorityOrder());
		rule.setActive(true);
		rule.setCreatedAt(Instant.now());
		return rules.save(rule);
	}

	@PostMapping("/test")
	public TestRoutingResponse testRouting(Authentication authentication, @Valid @RequestBody TestRoutingRequest request) {
		PlatformPrincipal principal = requireAdmin(authentication);
		List<AssignmentRule> candidates = rules.findByInstanceIdAndTableIdAndActiveTrueOrderByPriorityOrderAsc(
				principal.getInstanceId(), request.tableId());
		AssignmentRule matched = candidates.stream()
				.filter(r -> r.getConditionField().isBlank()
						|| r.getConditionValue().equalsIgnoreCase(request.fieldValue() == null ? "" : request.fieldValue().trim()))
				.findFirst()
				.orElse(null);

		if (matched == null) {
			return new TestRoutingResponse(false, "", "", "", "No matching assignment rule");
		}

		List<PlatformUser> instanceUsers = users.findByInstanceIdOrderByDisplayNameAsc(principal.getInstanceId());
		String assigned = "";
		if (!instanceUsers.isEmpty()) {
			int idx = 0;
			if (!matched.getLastAssignedUser().isBlank()) {
				for (int i = 0; i < instanceUsers.size(); i++) {
					if (instanceUsers.get(i).getUsername().equalsIgnoreCase(matched.getLastAssignedUser())) {
						idx = (i + 1) % instanceUsers.size();
						break;
					}
				}
			}
			assigned = instanceUsers.get(idx).getUsername();
			matched.setLastAssignedUser(assigned);
			rules.save(matched);
		}
		return new TestRoutingResponse(true, matched.getName(), matched.getStrategy(), matched.getTargetGroup(), assigned);
	}

	private PlatformPrincipal requireAdmin(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal
				&& "ADMIN".equalsIgnoreCase(platformPrincipal.getRole())) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
	}

	public record CreateRuleRequest(
			@NotBlank String name,
			@NotNull UUID tableId,
			String conditionField,
			String conditionValue,
			String strategy,
			String targetGroup,
			String requiredSkill,
			int priorityOrder
	) {}

	public record TestRoutingRequest(@NotNull UUID tableId, String fieldValue) {}
	public record TestRoutingResponse(boolean matched, String ruleName, String strategy, String targetGroup, String assignedUser) {}
}
