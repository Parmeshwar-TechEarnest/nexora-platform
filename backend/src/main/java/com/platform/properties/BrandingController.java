package com.platform.properties;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/branding")
public class BrandingController {

	private final BrandingService brandingService;

	public BrandingController(BrandingService brandingService) {
		this.brandingService = brandingService;
	}

	@GetMapping
	public BrandingResponse get(
			@RequestParam(name = "instance", required = false) String instance,
			Authentication authentication
	) {
		if (instance != null && !instance.isBlank()) {
			return brandingService.forSlug(instance);
		}
		if (authentication != null && authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return brandingService.forPrincipal(principal);
		}
		throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Instance is required when not signed in");
	}

	@PutMapping
	public BrandingResponse save(Authentication authentication, @Valid @RequestBody BrandingResponse request) {
		if (!(authentication.getPrincipal() instanceof PlatformPrincipal principal)) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
		}
		return brandingService.save(principal, request);
	}
}
