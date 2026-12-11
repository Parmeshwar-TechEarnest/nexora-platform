package com.platform.apikeys;

import com.platform.auth.PlatformPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/api-keys")
public class ApiKeyController {

	private final ApiKeyService apiKeyService;

	public ApiKeyController(ApiKeyService apiKeyService) {
		this.apiKeyService = apiKeyService;
	}

	@GetMapping
	public List<ApiKeyResponse> list(Authentication authentication) {
		return apiKeyService.list(principal(authentication));
	}

	@PostMapping
	public ApiKeyResponse create(Authentication authentication, @RequestBody CreateApiKeyRequest request) {
		return apiKeyService.create(principal(authentication), request);
	}

	@DeleteMapping("/{keyId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void revoke(Authentication authentication, @PathVariable UUID keyId) {
		apiKeyService.revoke(principal(authentication), keyId);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication != null && authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
