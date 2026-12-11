package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tables/{tableId}/ui-policies")
public class UiPolicyController {

	private final UiPolicyService uiPolicyService;

	public UiPolicyController(UiPolicyService uiPolicyService) {
		this.uiPolicyService = uiPolicyService;
	}

	@GetMapping
	public List<UiPolicyResponse> list(Authentication authentication, @PathVariable UUID tableId) {
		return uiPolicyService.list(principal(authentication), tableId);
	}

	@PostMapping
	public UiPolicyResponse create(
			Authentication authentication,
			@PathVariable UUID tableId,
			@RequestBody SaveUiPolicyRequest request
	) {
		return uiPolicyService.create(principal(authentication), tableId, request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		return (PlatformPrincipal) authentication.getPrincipal();
	}

}
