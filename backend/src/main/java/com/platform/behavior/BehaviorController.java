package com.platform.behavior;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
public class BehaviorController {

	private final BehaviorService behaviorService;

	public BehaviorController(BehaviorService behaviorService) {
		this.behaviorService = behaviorService;
	}

	@GetMapping("/api/approvals")
	public List<ApprovalResponse> approvals(Authentication authentication) {
		return behaviorService.approvals(principal(authentication));
	}

	@PostMapping("/api/approvals/{approvalId}/decide")
	public ApprovalResponse decide(
			Authentication authentication,
			@PathVariable UUID approvalId,
			@Valid @RequestBody DecideRequest request
	) {
		return behaviorService.decide(principal(authentication), approvalId, request.decision());
	}

	@GetMapping("/api/notifications")
	public List<NotificationResponse> notifications(Authentication authentication) {
		return behaviorService.notifications(principal(authentication));
	}

	@GetMapping("/api/tables/{tableId}/records/{recordId}/slas")
	public List<SlaClockResponse> clocks(
			Authentication authentication,
			@PathVariable UUID tableId,
			@PathVariable UUID recordId
	) {
		return behaviorService.clocks(principal(authentication), tableId, recordId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal platformPrincipal) {
			return platformPrincipal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
