package com.platform.applications;

import com.platform.auth.PlatformPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/applications")
public class ApplicationCatalogController {

	private final ApplicationCatalogService catalogService;

	public ApplicationCatalogController(ApplicationCatalogService catalogService) {
		this.catalogService = catalogService;
	}

	@GetMapping
	public List<ApplicationResponse> list(Authentication authentication) {
		return catalogService.list(principal(authentication));
	}

	@PostMapping("/{code}/install")
	public ApplicationResponse install(Authentication authentication, @PathVariable String code) {
		return catalogService.install(principal(authentication), code);
	}

	@PostMapping("/{code}/upgrade")
	public ApplicationResponse upgrade(Authentication authentication, @PathVariable String code) {
		return catalogService.upgrade(principal(authentication), code);
	}

	@GetMapping("/{code}/contents")
	public PackageContentsResponse contents(Authentication authentication, @PathVariable String code) {
		return catalogService.contents(principal(authentication), code);
	}

	@GetMapping("/upgrades")
	public List<UpgradeEventResponse> upgrades(Authentication authentication) {
		return catalogService.upgradeHistory(principal(authentication));
	}

	private PlatformPrincipal principal(Authentication authentication) {
		if (authentication.getPrincipal() instanceof PlatformPrincipal principal) {
			return principal;
		}
		throw new org.springframework.web.server.ResponseStatusException(
				org.springframework.http.HttpStatus.UNAUTHORIZED,
				"Authentication required"
		);
	}

}
