package com.platform.catalog;

import com.platform.auth.PlatformPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/catalogs")
public class ServiceCatalogController {

	private final ServiceCatalogService catalogService;

	public ServiceCatalogController(ServiceCatalogService catalogService) {
		this.catalogService = catalogService;
	}

	@GetMapping
	public List<CatalogListResponse> list(Authentication authentication) {
		return catalogService.list(principal(authentication));
	}

	@PostMapping("/items/{itemId}/submit")
	public CatalogSubmitResponse submit(
			Authentication authentication,
			@PathVariable UUID itemId,
			@Valid @RequestBody CatalogSubmitRequest request
	) {
		return catalogService.submit(principal(authentication), itemId, request);
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
	}

}
